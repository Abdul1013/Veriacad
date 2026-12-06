SELECT format('CREATE ROLE award_public LOGIN PASSWORD %L', :'public_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='award_public');
\gexec
ALTER ROLE award_public LOGIN PASSWORD :'public_password';
SELECT format('CREATE ROLE award_private LOGIN PASSWORD %L', :'private_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='award_private');
\gexec
ALTER ROLE award_private LOGIN PASSWORD :'private_password';
SELECT format('CREATE ROLE award_worker LOGIN PASSWORD %L', :'worker_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='award_worker');
\gexec
ALTER ROLE award_worker LOGIN PASSWORD :'worker_password';
