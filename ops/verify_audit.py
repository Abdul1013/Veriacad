"""Verify an auditor JSON/CSV export against a separately retained checkpoint. Standard library only."""
import argparse
import csv
import hashlib
import json
import re
import sys
from pathlib import Path

FIELDS = ("sequence_no", "previous_hash", "institution", "actor", "event_type", "entity", "recorded_us", "detail")
GENESIS = "0" * 64


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("duplicate JSON field")
        result[key] = value
    return result


def read_events(source, csv_format):
    if csv_format:
        records = csv.DictReader(source)
        if records.fieldnames != list(FIELDS) + ["event_hash"]:
            raise ValueError("invalid CSV header")
        return records
    return json.load(source, object_pairs_hook=unique_object)["events"]


def verify(events, checkpoint=None):
    previous = GENESIS
    position = 0
    if checkpoint is not None and (not isinstance(checkpoint, dict) or set(checkpoint) != {"sequence","hash"}
            or type(checkpoint["sequence"]) is not int or checkpoint["sequence"] < 1
            or not isinstance(checkpoint["hash"],str) or not re.fullmatch("[0-9a-f]{64}",checkpoint["hash"])):
        raise ValueError("invalid checkpoint")
    for position, event in enumerate(events, 1):
        if set(event) != set(FIELDS) | {"event_hash"}:
            raise ValueError(f"unexpected columns at sequence {position}")
        if position == 1 and event["event_type"] != "COVERAGE_START":
            raise ValueError("missing migration boundary at sequence 1")
        numeric = {"sequence_no", "recorded_us"}
        if any(not isinstance(event[key],str) for key in set(FIELDS) - numeric) or any(
                type(event[key]) not in (int,str) or not re.fullmatch(r"[0-9]+",str(event[key])) for key in numeric):
            raise ValueError(f"invalid field type at sequence {position}")
        fields = [str(event[key]).encode("utf-8") for key in FIELDS]
        digest = hashlib.sha256(b"".join(str(len(field)).encode("ascii") + b":" + field for field in fields)).hexdigest()
        if (str(event["sequence_no"]) != str(position) or event["previous_hash"] != previous
                or event["event_hash"] != digest):
            raise ValueError(f"chain mismatch at sequence {position}")
        if checkpoint and position == checkpoint["sequence"] and digest != checkpoint["hash"]:
            raise ValueError(f"checkpoint mismatch at sequence {position}")
        previous = digest
    if not position or (checkpoint and position < checkpoint["sequence"]):
        raise ValueError(f"missing history from sequence {position + 1}")
    return {"sequence": position, "hash": previous}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("export", type=Path)
    parser.add_argument("--checkpoint", type=Path, help="Compare a checkpoint previously retained in separate custody")
    parser.add_argument("--save-checkpoint", type=Path, help="Save the verified head to a new file exclusively")
    args = parser.parse_args()
    try:
        checkpoint = json.loads(args.checkpoint.read_text(), object_pairs_hook=unique_object) if args.checkpoint else None
        if args.checkpoint and checkpoint is None:
            raise ValueError("invalid checkpoint")
        with args.export.open(encoding="utf-8", newline="") as source:
            events = read_events(source, args.export.suffix.lower() == ".csv")
            head = verify(events, checkpoint)
        if args.save_checkpoint:
            with args.save_checkpoint.open("x", encoding="utf-8") as target:
                print(json.dumps(head), file=target)
        print(json.dumps(head))
    except (OSError, KeyError, TypeError, ValueError, csv.Error) as failure:
        print(str(failure), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
