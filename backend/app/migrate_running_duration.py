"""Add second-precision durations while preserving existing running records."""

from sqlalchemy import inspect

from app.database import engine


def migrate_duration_seconds(bind):
    inspector = inspect(bind)
    if "running_records" not in inspector.get_table_names():
        raise RuntimeError("running_records table does not exist")

    columns = {column["name"] for column in inspector.get_columns("running_records")}
    if "duration_minutes" not in columns:
        raise RuntimeError("running_records.duration_minutes column does not exist")
    if bind.dialect.name not in {"postgresql", "sqlite"}:
        raise RuntimeError(
            f"Duration migration is unsupported for {bind.dialect.name}"
        )

    with bind.begin() as connection:
        if "duration_seconds" not in columns:
            connection.exec_driver_sql(
                "ALTER TABLE running_records ADD COLUMN duration_seconds INTEGER"
            )
        connection.exec_driver_sql(
            "UPDATE running_records "
            "SET duration_seconds = duration_minutes * 60 "
            "WHERE duration_seconds IS NULL"
        )
        if bind.dialect.name == "postgresql":
            connection.exec_driver_sql(
                "ALTER TABLE running_records "
                "ALTER COLUMN duration_seconds SET NOT NULL"
            )


if __name__ == "__main__":
    migrate_duration_seconds(engine)
    print("running_records.duration_seconds is ready")
