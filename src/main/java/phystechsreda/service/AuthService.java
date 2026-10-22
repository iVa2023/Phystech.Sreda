package phystechsreda.service;

import phystechsreda.exception.AuthException;

import phystechsreda.model.User;

public interface AuthService {
    User register(String login, String password) throws AuthException;

    User login(String login, String password) throws AuthException;
}
