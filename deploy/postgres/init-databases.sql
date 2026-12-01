-- Runs once, the first time the postgres volume is initialised.
-- Database names are quoted because the JDBC URLs use mixed case.
CREATE DATABASE "userDB";
CREATE DATABASE "postsDB";
CREATE DATABASE "notificationDB";
