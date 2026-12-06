-- Signed lifecycle records and revocable holder shares. Public DB login may call only scoped read functions.
CREATE TABLE campus_states (
    award_id uuid PRIMARY KEY REFERENCES campus_awards, alias uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    status text NOT NULL CHECK(status IN ('ACTIVE','REVOKED')), decision_time text NOT NULL DEFAULT '',
    reason_code text NOT NULL DEFAULT '', public_reason text NOT NULL DEFAULT '', signature text NOT NULL
);
CREATE TABLE campus_state_backfill (award_id uuid PRIMARY KEY REFERENCES campus_awards);
INSERT INTO campus_state_backfill SELECT id FROM campus_awards;
CREATE TABLE campus_decisions (
    award_id uuid PRIMARY KEY REFERENCES campus_states, registrar uuid NOT NULL REFERENCES campus_accounts,
    reviewer text NOT NULL CHECK(reviewer IN ('reviewer-a','reviewer-b')), internal_notes varchar(320) NOT NULL
);
CREATE TABLE campus_shares (
    id uuid PRIMARY KEY, award_id uuid NOT NULL REFERENCES campus_awards, holder uuid NOT NULL REFERENCES campus_accounts,
    digest char(64) UNIQUE NOT NULL, purpose text NOT NULL CHECK(purpose IN ('EMPLOYMENT','GRAD_ADMISSIONS','PUBLIC_PORTFOLIO')),
    show_grade boolean NOT NULL, show_reference boolean NOT NULL, expires_at timestamptz NOT NULL,
    max_views integer NOT NULL CHECK(max_views BETWEEN 1 AND 10000), views integer NOT NULL DEFAULT 0,
    withdrawn boolean NOT NULL DEFAULT false, CHECK(views BETWEEN 0 AND max_views),
    CHECK(purpose='GRAD_ADMISSIONS' OR (NOT show_grade AND NOT show_reference))
);
CREATE INDEX campus_share_holder ON campus_shares(holder,id);
CREATE VIEW campus_verification_material AS
SELECT a.id,a.institution,a.degree_level,a.field_of_study,a.award_date,a.student_name,a.enrollment_ref,
       a.grade,a.signature,a.key_id,s.alias,s.status,s.decision_time,s.reason_code,s.public_reason,s.signature AS state_signature
FROM campus_awards a JOIN campus_states s ON s.award_id=a.id;
CREATE FUNCTION campus_serial_check(reference uuid) RETURNS SETOF campus_verification_material
LANGUAGE sql STABLE SECURITY DEFINER SET search_path=pg_catalog,public AS $$
    SELECT * FROM public.campus_verification_material WHERE id=reference
$$;
CREATE FUNCTION campus_share_check(token_digest text)
RETURNS TABLE(record public.campus_verification_material, purpose text, show_grade boolean, show_reference boolean)
LANGUAGE sql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
    WITH consumed AS (
        UPDATE public.campus_shares s SET views=s.views+1 WHERE s.digest=token_digest
          AND NOT s.withdrawn AND s.expires_at>clock_timestamp() AND s.views<s.max_views
        RETURNING s.award_id,s.purpose,s.show_grade,s.show_reference
    )
    SELECT m,c.purpose,c.show_grade,c.show_reference FROM consumed c JOIN public.campus_verification_material m ON m.id=c.award_id
$$;
REVOKE ALL ON FUNCTION campus_serial_check(uuid),campus_share_check(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION campus_serial_check(uuid),campus_share_check(text) TO award_public;
GRANT SELECT,INSERT ON campus_states,campus_decisions,campus_shares TO award_private;
GRANT UPDATE(status,decision_time,reason_code,public_reason,signature) ON campus_states TO award_private;
GRANT UPDATE(withdrawn) ON campus_shares TO award_private;
GRANT SELECT,DELETE,UPDATE(award_id) ON campus_state_backfill TO award_private;

CREATE FUNCTION campus_disclosure_event() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
DECLARE school text; actor text; kind text; ref text;
BEGIN
    SELECT institution INTO STRICT school FROM public.campus_awards WHERE id=NEW.award_id;
    IF TG_TABLE_NAME='campus_decisions' THEN
        actor:=NEW.registrar::text; kind:='CAMPUS_REVOKED'; ref:=NEW.award_id::text;
    ELSE
        actor:=NEW.holder::text; ref:=NEW.id::text;
        kind:=CASE WHEN TG_OP='INSERT' THEN 'SHARE_CREATED' ELSE 'SHARE_WITHDRAWN' END;
    END IF;
    PERFORM public.append_campus_event(school,actor,kind,ref,'');
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION campus_disclosure_event() FROM PUBLIC;
CREATE TRIGGER share_created AFTER INSERT ON campus_shares FOR EACH ROW EXECUTE FUNCTION campus_disclosure_event();
CREATE TRIGGER share_withdrawn AFTER UPDATE OF withdrawn ON campus_shares FOR EACH ROW
    WHEN (OLD.withdrawn IS DISTINCT FROM NEW.withdrawn) EXECUTE FUNCTION campus_disclosure_event();
CREATE TRIGGER campus_revoked AFTER INSERT ON campus_decisions FOR EACH ROW EXECUTE FUNCTION campus_disclosure_event();

CREATE FUNCTION audit_investigation_case() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
DECLARE school text; reference uuid; assignee text;
BEGIN
    SELECT a.institution,a.id,d.reviewer INTO school,reference,assignee FROM public.campus_states s
        JOIN public.campus_awards a ON a.id=s.award_id JOIN public.campus_decisions d ON d.award_id=a.id WHERE s.alias=NEW.alias;
    IF NOT FOUND THEN
        SELECT 'demo-school',credential_id,assigned_to INTO STRICT school,reference,assignee FROM public.review_items WHERE alias=NEW.alias;
    END IF;
    IF TG_OP='INSERT' THEN
        PERFORM public.append_campus_event(school,'worker','CASE_OPENED',NEW.id::text,NEW.rule_version || ':' || reference::text);
    ELSE
        PERFORM public.append_campus_event(school,assignee,'DISPOSITION_'||NEW.disposition,NEW.id::text,'');
    END IF;
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION audit_investigation_case() FROM PUBLIC;
DROP TRIGGER chain_case ON investigation_cases;
DROP TRIGGER chain_disposition ON investigation_cases;
CREATE TRIGGER chain_case AFTER INSERT ON investigation_cases FOR EACH ROW EXECUTE FUNCTION audit_investigation_case();
CREATE TRIGGER chain_disposition AFTER UPDATE OF disposition ON investigation_cases FOR EACH ROW
    WHEN (OLD.disposition IS DISTINCT FROM NEW.disposition) EXECUTE FUNCTION audit_investigation_case();

CREATE TABLE campus_review_reads (
    award_id uuid NOT NULL REFERENCES campus_decisions, reviewer text NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now()
);
GRANT INSERT(award_id,reviewer) ON campus_review_reads TO award_private;
CREATE FUNCTION audit_campus_review_read() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
BEGIN
    PERFORM public.append_campus_event((SELECT institution FROM public.campus_awards WHERE id=NEW.award_id),
        NEW.reviewer,'READ_CAMPUS_DECISION',NEW.award_id::text,'');
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION audit_campus_review_read() FROM PUBLIC;
CREATE TRIGGER campus_review_read AFTER INSERT ON campus_review_reads FOR EACH ROW EXECUTE FUNCTION audit_campus_review_read();
