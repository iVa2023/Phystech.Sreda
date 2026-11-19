package phystechsreda.controller.account;

import phystechsreda.model.auth.User;

public interface HomeController {
    void prepare(User user);

    void open(User user);
}
