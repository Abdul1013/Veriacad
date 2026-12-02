-- V2.1: reconstruct a claim and its committed decisions without exposing private revocation data.
CREATE TABLE IF NOT EXISTS run_receipts (
    run_id UUID NOT NULL REFERENCES worker_runs(id), event_id UUID NOT NULL REFERENCES verification_events(event_id),
    PRIMARY KEY(run_id,event_id)
);
CREATE TABLE IF NOT EXISTS run_cases (
    run_id UUID NOT NULL REFERENCES worker_runs(id), case_id UUID NOT NULL REFERENCES investigation_cases(id),
    PRIMARY KEY(run_id,case_id)
);
