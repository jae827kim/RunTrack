from sqlalchemy import create_engine, text

from app.migrate_running_duration import migrate_duration_seconds


def test_duration_migration_preserves_existing_minutes_and_is_repeatable():
    engine = create_engine("sqlite://")
    try:
        with engine.begin() as connection:
            connection.exec_driver_sql(
                "CREATE TABLE running_records ("
                "id INTEGER PRIMARY KEY, duration_minutes INTEGER NOT NULL)"
            )
            connection.exec_driver_sql(
                "INSERT INTO running_records (id, duration_minutes) VALUES (1, 3)"
            )

        migrate_duration_seconds(engine)
        migrate_duration_seconds(engine)

        with engine.connect() as connection:
            assert connection.scalar(
                text("SELECT duration_seconds FROM running_records WHERE id = 1")
            ) == 180
            assert connection.scalar(
                text("SELECT duration_minutes FROM running_records WHERE id = 1")
            ) == 3
    finally:
        engine.dispose()
