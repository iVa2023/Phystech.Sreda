package phystechsreda.model.account;

public record DormLocation(String buildingOrBlock, String roomNumber) {
    public DormLocation {
        buildingOrBlock = (buildingOrBlock == null) ? "" : buildingOrBlock.strip();
        roomNumber = (roomNumber == null) ? "" : roomNumber.strip();
    }

    public boolean isSpecified() {
        return !buildingOrBlock.isEmpty() && !roomNumber.isEmpty();
    }
}