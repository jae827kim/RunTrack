"""Add the optional age column to an existing users table."""

from sqlalchemy import inspect, text

from app.database import engine


def add_user_age(bind):
    with bind.begin() as connection:
        columns = inspect(connection).get_columns("users")
        if not any(column["name"] == "age" for column in columns):
            connection.execute(text("ALTER TABLE users ADD COLUMN age INTEGER"))


if __name__ == "__main__":
    add_user_age(engine)
    print("users.age column is ready")
