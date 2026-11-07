package phystechsreda.service;

import phystechsreda.exception.AuthException;

import phystechsreda.model.RegistrationData;
import phystechsreda.model.School;
import phystechsreda.model.User;

public interface AuthService {
    String validateEmail(String email) throws AuthException;

    String validatePassword(String password) throws AuthException;

    String validateName(String name) throws AuthException;

    String validatePhone(String phone) throws AuthException;

    School validateSchool(School school) throws AuthException;

    int validateCourse(int course) throws AuthException;

    User register(RegistrationData data) throws AuthException;

    User login(String email, String password) throws AuthException;
}
