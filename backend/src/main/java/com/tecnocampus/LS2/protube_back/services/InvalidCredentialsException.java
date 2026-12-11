package com.tecnocampus.LS2.protube_back.services;

/**
 * Thrown on a failed login. The message is the same whether the username, the email or the password
 * is wrong, so nobody can find out which accounts exist.
 */
public class InvalidCredentialsException extends LocalizedException {

    public InvalidCredentialsException() {
        super("error.credentials.invalid", "Invalid username, email or password");
    }
}
