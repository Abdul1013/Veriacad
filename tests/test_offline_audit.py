"""Check malformed proof inputs and checkpoint boundaries using the release verifier and demo export."""
import copy
import json
from pathlib import Path
import unittest
import sys
from io import StringIO

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ops"))
from verify_audit import read_events, verify


class OfflineAuditTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.events = json.loads((ROOT / "traces/audit-export.json").read_text())["events"]
        cls.head = json.loads((ROOT / "traces/audit-checkpoint.json").read_text())

    def test_empty_input_and_invalid_checkpoint(self):
        with self.assertRaisesRegex(ValueError, "missing history"):
            verify([], self.head)
        for malformed in ({}, {"sequence":0,"hash":self.head["hash"]}, {"sequence":1,"hash":"bad"}):
            with self.assertRaisesRegex(ValueError, "invalid checkpoint"):
                verify(self.events, malformed)

    def test_ambiguous_serializations(self):
        with self.assertRaisesRegex(ValueError, "duplicate JSON field"):
            read_events(StringIO('{"events":[],"events":[]}'),False)
        with self.assertRaisesRegex(ValueError, "invalid CSV header"):
            read_events(StringIO("sequence_no,sequence_no\n1,1\n"),True)

    def test_prefix_and_independent_head(self):
        prefix = verify(self.events[:1])
        self.assertEqual(verify(self.events, prefix), self.head)
        with self.assertRaisesRegex(ValueError, "checkpoint mismatch"):
            verify(self.events, dict(self.head, hash="0"*64))

    def test_changed_actor_gap_and_unexpected_column(self):
        changed = copy.deepcopy(self.events)
        changed[1]["actor"] = "altered"
        with self.assertRaisesRegex(ValueError, "mismatch at sequence 2"):
            verify(changed)
        with self.assertRaisesRegex(ValueError, "mismatch at sequence 2"):
            verify(self.events[:1]+self.events[2:])
        with self.assertRaisesRegex(ValueError, "unexpected columns"):
            verify([dict(self.events[0],private_note="synthetic canary")])


if __name__ == "__main__":
    unittest.main()
