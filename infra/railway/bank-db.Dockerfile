# Railway: one bank's own Postgres server. TP_TENANT_ID (aurora, meridian or saffron) marks the
# database with the bank that owns it, as infra/local does. Data lives on a Railway volume.
FROM postgres:17
COPY infra/local/init/10-tenant-marker.sh /docker-entrypoint-initdb.d/10-tenant-marker.sh
# A Railway volume has lost+found at its root, so keep the data one folder down.
ENV PGDATA=/var/lib/postgresql/data/pgdata
