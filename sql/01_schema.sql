CREATE TABLE IF NOT EXISTS users (
                                     id            BIGINT       AUTO_INCREMENT PRIMARY KEY,
                                     username      VARCHAR(50)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname      VARCHAR(50),
    created_at    TIMESTAMP    NOT NULL,
    CONSTRAINT uk_users_username UNIQUE (username)
    );