# Railway: the shared control-plane Postgres (non-personal configuration). Data lives on a Railway volume.
FROM postgres:17
ENV PGDATA=/var/lib/postgresql/data/pgdata
