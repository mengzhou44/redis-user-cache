CREATE TABLE users (
    id          VARCHAR(36)  PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL UNIQUE,
    age         INTEGER      NOT NULL,
    created_at  TIMESTAMP    NOT NULL
);
