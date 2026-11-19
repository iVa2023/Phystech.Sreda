package phystechsreda.controller;

import phystechsreda.model.User;

public interface HomeController {
    void prepare(User user);

    void open(User user);
}
