CREATE TABLE profiles (
    user_id         BIGINT PRIMARY KEY REFERENCES users (id),
    nickname        VARCHAR(24),
    puuid           VARCHAR(100) UNIQUE,
    game_name       VARCHAR(50),
    tag_line        VARCHAR(20),
    show_in_ranking BOOLEAN NOT NULL DEFAULT FALSE
);
