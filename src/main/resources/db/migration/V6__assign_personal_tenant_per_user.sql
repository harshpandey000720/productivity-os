UPDATE users
SET tenant_id = gen_random_uuid()::text
WHERE tenant_id IS NULL
   OR btrim(tenant_id) = ''
   OR tenant_id = 'default-tenant';
UPDATE task AS t
SET tenant_id = u.tenant_id
    FROM users AS u
WHERE t.user_id = u.id;
ALTER TABLE users
    ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE task
    ALTER COLUMN tenant_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_id_tenant_id
    ON users (id, tenant_id);
CREATE INDEX IF NOT EXISTS ix_task_tenant_user
    ON task (tenant_id, user_id);
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_task_user_tenant'
    ) THEN
ALTER TABLE task
    ADD CONSTRAINT fk_task_user_tenant
        FOREIGN KEY (user_id, tenant_id)
            REFERENCES users (id, tenant_id);
END IF;
END $$;