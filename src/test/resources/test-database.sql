-- Runs as the container's superuser before the service starts, like the users from charts/service-db.
CREATE ROLE availability LOGIN PASSWORD 'availability';
CREATE ROLE availability_debezium LOGIN PASSWORD 'availability_debezium';
ALTER DATABASE availability OWNER TO availability;
