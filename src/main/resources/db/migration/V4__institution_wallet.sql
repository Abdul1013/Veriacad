-- Add isolated campus identities and holder-owned enrollments. Existing v2 credentials keep their original format.
CREATE TABLE campus_institutions (
    code varchar(16) PRIMARY KEY, name varchar(120) UNIQUE NOT NULL
);
INSERT INTO campus_institutions VALUES ('NORTH','North Valley University'),('COAST','Coastal Institute'),('LAKE','Lakeview University');

CREATE TABLE campus_accounts (
    id uuid PRIMARY KEY, email varchar(254) UNIQUE NOT NULL, password_hash text NOT NULL,
    role text NOT NULL CHECK (role IN ('STUDENT','REGISTRAR')),
    institution varchar(16) REFERENCES campus_institutions,
    CHECK ((role='REGISTRAR') = (institution IS NOT NULL))
);
CREATE TABLE campus_sessions (
    id uuid PRIMARY KEY, account_id uuid NOT NULL REFERENCES campus_accounts,
    current_digest char(64) NOT NULL, expires_at timestamptz NOT NULL, revoked boolean NOT NULL DEFAULT false
);
CREATE TABLE campus_refresh_tokens (
    digest char(64) PRIMARY KEY, session_id uuid NOT NULL REFERENCES campus_sessions
);
CREATE TABLE campus_enrollments (
    id uuid PRIMARY KEY, institution varchar(16) NOT NULL REFERENCES campus_institutions,
    enrollment_ref varchar(48) NOT NULL, UNIQUE(institution,enrollment_ref),
    digest char(64) UNIQUE, expires_at timestamptz, holder_id uuid REFERENCES campus_accounts, claimed_at timestamptz,
    CHECK ((holder_id IS NULL) = (claimed_at IS NULL))
);
CREATE INDEX campus_holder_awards ON campus_enrollments(holder_id);
CREATE TABLE campus_awards (
    id uuid PRIMARY KEY, institution varchar(16) NOT NULL REFERENCES campus_institutions,
    registrar uuid NOT NULL REFERENCES campus_accounts, request_key uuid NOT NULL, request_hash char(64) NOT NULL,
    degree_level text NOT NULL CHECK (degree_level IN ('BACHELORS','MASTERS','PHD','DIPLOMA','POSTGRAD_CERTIFICATE')),
    field_of_study varchar(120) NOT NULL, award_date date NOT NULL, student_name varchar(120) NOT NULL,
    enrollment_ref varchar(48) NOT NULL, grade varchar(12), signature text NOT NULL, key_id text NOT NULL,
    UNIQUE(institution,request_key),
    FOREIGN KEY(institution,enrollment_ref) REFERENCES campus_enrollments(institution,enrollment_ref)
);

-- All tenant events share the existing serialized head and the original framing contract.
CREATE FUNCTION append_campus_event(school text, actor_id text, kind text, entity_id text, metadata text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
DECLARE
    pos bigint;
    parent text;
    stamp bigint;
BEGIN
    PERFORM pg_advisory_xact_lock(7173420952603);
    SELECT sequence_no+1,event_hash INTO STRICT pos,parent FROM public.audit_events ORDER BY sequence_no DESC LIMIT 1;
    stamp := (extract(epoch FROM clock_timestamp())*1000000)::bigint;
    INSERT INTO public.audit_events VALUES(pos,parent,school,actor_id,kind,entity_id,stamp,metadata,
        public.audit_digest(pos::text,parent,school,actor_id,kind,entity_id,stamp::text,metadata));
END $$;
REVOKE ALL ON FUNCTION append_campus_event(text,text,text,text,text) FROM PUBLIC;

CREATE FUNCTION capture_campus_award() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
BEGIN
    IF TG_TABLE_NAME='campus_awards' THEN
        PERFORM public.append_campus_event(NEW.institution,NEW.registrar::text,'CAMPUS_ISSUED',NEW.id::text,'');
    ELSE
        IF NEW.holder_id IS NOT NULL THEN
            PERFORM public.append_campus_event(NEW.institution,NEW.holder_id::text,'HOLDER_CLAIMED',NEW.id::text,'');
        ELSE
            PERFORM public.append_campus_event(NEW.institution,'registrar','CLAIM_CODE_ROTATED',NEW.id::text,'');
        END IF;
    END IF;
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION capture_campus_award() FROM PUBLIC;
CREATE TRIGGER campus_issued AFTER INSERT ON campus_awards FOR EACH ROW EXECUTE FUNCTION capture_campus_award();
CREATE TRIGGER campus_claimed AFTER UPDATE ON campus_enrollments FOR EACH ROW
    WHEN (OLD.holder_id IS DISTINCT FROM NEW.holder_id OR OLD.digest IS DISTINCT FROM NEW.digest) EXECUTE FUNCTION capture_campus_award();

GRANT SELECT ON campus_institutions,campus_accounts,campus_awards,campus_enrollments,campus_sessions,campus_refresh_tokens TO award_private;
GRANT INSERT ON campus_accounts,campus_awards,campus_enrollments,campus_sessions,campus_refresh_tokens TO award_private;
GRANT UPDATE(current_digest,revoked) ON campus_sessions TO award_private;
GRANT UPDATE(digest,expires_at,holder_id,claimed_at) ON campus_enrollments TO award_private;
