-- Flyway migrator only. Triggers serve the lifecycle, investigation, review and control transactions.
-- Quiesce writes before taking the count used in the migration boundary.
LOCK TABLE credential_audit_events, investigation_cases, review_access, worker_control IN SHARE ROW EXCLUSIVE MODE;

CREATE TABLE audit_events (
    sequence_no bigint PRIMARY KEY CHECK (sequence_no > 0),
    previous_hash text NOT NULL,
    institution text NOT NULL,
    actor text NOT NULL,
    event_type text NOT NULL,
    entity text NOT NULL,
    recorded_us bigint NOT NULL,
    detail text NOT NULL,
    event_hash text NOT NULL
);

-- All eight fields are UTF-8 strings framed by decimal byte length and a colon.
CREATE FUNCTION audit_digest(VARIADIC fields text[]) RETURNS text
LANGUAGE sql IMMUTABLE STRICT SET search_path = pg_catalog AS $$
    SELECT encode(sha256(convert_to(string_agg(octet_length(convert_to(value,'UTF8'))::text || ':' || value, '' ORDER BY position),'UTF8')), 'hex')
    FROM unnest(fields) WITH ORDINALITY AS entry(value, position)
$$;

CREATE FUNCTION append_audit_event(actor_name text, kind text, reference text, description text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, public AS $$
DECLARE
    next_sequence bigint;
    previous text;
    event_time bigint;
BEGIN
    PERFORM pg_advisory_xact_lock(7173420952603);
    SELECT sequence_no + 1, event_hash INTO next_sequence, previous
        FROM public.audit_events ORDER BY sequence_no DESC LIMIT 1;
    next_sequence := coalesce(next_sequence, 1);
    previous := coalesce(previous, repeat('0',64));
    event_time := (extract(epoch FROM clock_timestamp()) * 1000000)::bigint;
    INSERT INTO public.audit_events VALUES (next_sequence, previous, 'demo-school', actor_name, kind, reference,
        event_time, description, public.audit_digest(next_sequence::text, previous, 'demo-school', actor_name,
        kind, reference, event_time::text, description));
END $$;
REVOKE ALL ON FUNCTION append_audit_event(text,text,text,text) FROM PUBLIC;

CREATE FUNCTION capture_audit_event() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, public AS $$
BEGIN
    IF TG_TABLE_NAME = 'credential_audit_events' THEN
        PERFORM public.append_audit_event(CASE NEW.event_type WHEN 'ISSUED' THEN 'issuer-demo' ELSE 'registrar-demo' END,
            NEW.event_type, NEW.credential_id::text, '');
    ELSIF TG_TABLE_NAME = 'investigation_cases' THEN
        IF TG_OP = 'INSERT' THEN
            PERFORM public.append_audit_event('worker','CASE_OPENED',NEW.id::text,
                NEW.rule_version || ':' || (SELECT credential_id FROM public.review_items WHERE alias=NEW.alias));
        ELSE
            PERFORM public.append_audit_event((SELECT assigned_to FROM public.review_items WHERE alias=NEW.alias),
                'DISPOSITION_' || NEW.disposition, NEW.id::text, '');
        END IF;
    ELSIF TG_TABLE_NAME = 'review_access' THEN
        IF NEW.action = 'READ_DECISION' THEN
            PERFORM public.append_audit_event(NEW.reviewer, NEW.action, NEW.credential_id::text, '');
        END IF;
    ELSIF TG_TABLE_NAME = 'worker_control' THEN
        PERFORM public.append_audit_event('operator-demo',CASE WHEN NEW.enabled THEN 'RESUMED' ELSE 'STOPPED' END,
            'worker',NEW.generation::text);
    END IF;
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION capture_audit_event() FROM PUBLIC;

CREATE TRIGGER chain_lifecycle AFTER INSERT ON credential_audit_events FOR EACH ROW EXECUTE FUNCTION capture_audit_event();
CREATE TRIGGER chain_case AFTER INSERT ON investigation_cases FOR EACH ROW EXECUTE FUNCTION capture_audit_event();
CREATE TRIGGER chain_disposition AFTER UPDATE OF disposition ON investigation_cases FOR EACH ROW
    WHEN (OLD.disposition IS DISTINCT FROM NEW.disposition) EXECUTE FUNCTION capture_audit_event();
CREATE TRIGGER chain_review AFTER INSERT ON review_access FOR EACH ROW EXECUTE FUNCTION capture_audit_event();
CREATE TRIGGER chain_control AFTER UPDATE ON worker_control FOR EACH ROW WHEN (OLD.enabled IS DISTINCT FROM NEW.enabled)
    EXECUTE FUNCTION capture_audit_event();

SELECT append_audit_event('migration','COVERAGE_START','v2',
    'prior_lifecycle_events=' || count(*) || ',prior_cases=' || (SELECT count(*) FROM investigation_cases)
    || ',prior_review_actions=' || (SELECT count(*) FROM review_access)) FROM credential_audit_events;
-- Runtime identities can cause approved triggers to fire. Only the private API can read the ledger.
GRANT SELECT ON audit_events TO award_private;
