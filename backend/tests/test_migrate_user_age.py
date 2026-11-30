from sqlalchemy import create_engine, inspect, text

from app.migrate_user_age import add_user_age


def test_add_age_preserves_existing_users_and_is_idempotent():
    engine = create_engine("sqlite://")
    with engine.begin() as connection:
        connection.execute(text("CREATE TABLE users (id INTEGER PRIMARY KEY, username TEXT NOT NULL)"))
        connection.execute(text("INSERT INTO users (id, username) VALUES (1, 'runner')"))
    add_user_age(engine)
    add_user_age(engine)
    assert [column["name"] for column in inspect(engine).get_columns("users")].count("age") == 1
    with engine.connect() as connection:
        assert connection.execute(text("SELECT id, username, age FROM users")).one() == (1, "runner", None)
    engine.dispose()
