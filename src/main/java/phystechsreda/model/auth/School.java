package phystechsreda.model.auth;

public enum School {
    FPMI("ФПМИ"),
    LFI("ЛФИ"),
    FRKT("ФРКТ"),
    FAKT("ФАКТ"),
    FEFM("ФЭФМ"),
    FBMF("ФБМФ"),
    VSHPI("ВШПИ"),
    VSHM("ВШМ"),
    SHIR("ШИР"),
    KNT("КНТ"),
    FBVT("ФБВТ"),
    PISH_FALT("ПИШ ФАЛТ"),
    VSHSI("ВШСИ");

    private final String title;

    School(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
