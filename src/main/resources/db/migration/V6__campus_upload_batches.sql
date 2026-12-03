-- Completed batch, row outcomes and all successful awards commit together under the campus registrar.
CREATE TABLE campus_upload_batches (
    id uuid PRIMARY KEY, institution text NOT NULL REFERENCES campus_institutions, registrar uuid NOT NULL REFERENCES campus_accounts,
    request_key uuid NOT NULL, request_digest char(64) NOT NULL, total integer NOT NULL CHECK(total BETWEEN 1 AND 1000),
    succeeded integer NOT NULL DEFAULT 0, failed integer NOT NULL DEFAULT 0, result jsonb,
    state text NOT NULL DEFAULT 'PROCESSING' CHECK(state IN ('PROCESSING','COMPLETED','PARTIAL_FAILURE','FAILED')),
    created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(institution,request_key)
);
GRANT SELECT,INSERT ON campus_upload_batches TO award_private;
GRANT UPDATE(succeeded,failed,result,state) ON campus_upload_batches TO award_private;
CREATE FUNCTION capture_completed_upload() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
BEGIN
    PERFORM public.append_campus_event(NEW.institution,NEW.registrar::text,'BATCH_COMPLETED',NEW.id::text,
        'succeeded='||NEW.succeeded||',failed='||NEW.failed);
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION capture_completed_upload() FROM PUBLIC;
CREATE TRIGGER campus_batch_closed AFTER UPDATE OF state ON campus_upload_batches FOR EACH ROW
    WHEN (OLD.state='PROCESSING' AND NEW.state<>'PROCESSING') EXECUTE FUNCTION capture_completed_upload();
