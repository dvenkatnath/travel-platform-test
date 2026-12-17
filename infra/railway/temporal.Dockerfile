# Railway: single-node Temporal for the booking workflow, as in the single-server demo.
FROM temporalio/temporal:latest
CMD ["server", "start-dev", "--ip", "::", "--db-filename", "/home/temporal/data/temporal.db", "--headless"]
