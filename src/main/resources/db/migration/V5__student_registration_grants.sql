-- CampusSessions can register only students. Staff provisioning uses the separate migration identity.
ALTER TABLE campus_accounts ALTER COLUMN role SET DEFAULT 'STUDENT';
REVOKE INSERT ON campus_accounts FROM award_private;
GRANT INSERT(id,email,password_hash) ON campus_accounts TO award_private;
