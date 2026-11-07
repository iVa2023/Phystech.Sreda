CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    phone VARCHAR(12) NOT NULL UNIQUE,
    school VARCHAR(10) NOT NULL,
    course SMALLINT NOT NULL CHECK (course BETWEEN 1 AND 6),
    email_verified BOOLEAN NOT NULL
);
