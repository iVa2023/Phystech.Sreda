package phystechsreda.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class Marketplace {
    public enum Offer { RENT, SALE, BOTH }
    public enum Terms { FREE, FEE, DEPOSIT }
    public enum Action { RENT, BUY, SWAP }
    public enum DepositDecision { RETURNED, REFUND_DUE, RETAINED }
    public enum Stage { PENDING, APPROVED, ISSUED, OVERDUE, RETURNED, SOLD, DECLINED, CANCELLED }

    public record Period(LocalDate from, LocalDate until) {
        public Period {
            if (from == null || until == null || until.isBefore(from))
                throw new IllegalArgumentException("Проверьте начало и конец периода.");
        }
        public boolean overlaps(Period other) {
            return !until.isBefore(other.from) && !other.until.isBefore(from);
        }
    }

    public record Card(String title, String description, String category, String condition,
                       Offer offer, Terms terms, BigDecimal rentAmount, BigDecimal price,
                       String photo, String building, String floor, String room, int minimumRating) {
        public Card {
            if (price != null) price = price.stripTrailingZeros();
            if (rentAmount != null) rentAmount = rentAmount.stripTrailingZeros();
        }
        public Card withPresentation(String description, String photo) {
            return new Card(title,description,category,condition,offer,terms,rentAmount,price,photo,building,floor,room,minimumRating);
        }
    }
    public record Rating(int stars, String comment) {}
    public static final class Request {
        public UUID id = UUID.randomUUID();
        public UUID applicant, offeredItem, event;
        public UUID buyoutRental;
        public DepositDecision depositDecision;
        public String eventVersion;
        public Action action;
        public Stage stage = Stage.PENDING;
        public Period dates;
        public Period proposedDates;
        public long rescheduleRequestedAt;
        public LocalDate extension;
        public BigDecimal deposit;
        public long submitted;
        public boolean ownerHanded, partnerReceived, partnerReturned, ownerAccepted, depositPaid, depositReturned;
        public Map<UUID, Rating> reviews = new LinkedHashMap<>();
        public Rating itemReview;
        public Set<String> reminders = new HashSet<>();

        public boolean held() { return stage == Stage.ISSUED || stage == Stage.OVERDUE; }
        public boolean reserved() { return stage == Stage.APPROVED || held(); }
        public boolean finished() { return stage == Stage.RETURNED || stage == Stage.SOLD; }
    }

    public static final class Complaint {
        public UUID id = UUID.randomUUID(), reporter, subject;
        public String reason, resolution;
    }

    public static final class Item {
        @JsonIgnore public UUID id, owner;
        @JsonIgnore public ListingStatus status;
        @JsonIgnore public Card card;
        // Additional card fields also live here so existing goods columns stay authoritative.
        public Offer offer = Offer.SALE;
        public Terms terms = Terms.FREE;
        public BigDecimal rentAmount;
        public String photo = "", building = "", floor = "", room = "";
        public int minimumRating;
        public boolean broken, sold, removed, moderatorHidden, awaitingReview;
        public Card hiddenCard;
        public List<Period> closed = new ArrayList<>();
        public Map<UUID, Request> requests = new LinkedHashMap<>();
        public Map<UUID, Complaint> complaints = new LinkedHashMap<>();
        public void setCard(Card value) {
            card = value;
            offer = value.offer(); terms = value.terms(); rentAmount = value.rentAmount();
            photo = value.photo(); building = value.building(); floor = value.floor(); room = value.room();
            minimumRating = value.minimumRating();
        }
    }

    public static final class Wanted {
        public UUID id = UUID.randomUUID();
        public String description, conditions;
        public Period dates;
        public long expires;
        public boolean found;
        public Set<UUID> replies = new LinkedHashSet<>();
    }
    public static final class Member {
        @JsonIgnore public UUID id;
        @JsonIgnore public String phone, name;
        @JsonIgnore public boolean accountBlocked;
        public boolean blocked, muted;
        public Set<UUID> favorites = new LinkedHashSet<>();
        public Set<String> subscriptions = new LinkedHashSet<>();
        public Map<UUID, Wanted> wanted = new LinkedHashMap<>();
        public Map<UUID, Complaint> taskComplaints = new LinkedHashMap<>();
        public List<String> messages = new ArrayList<>();
    }
    public record Event(UUID owner, String status, String starts, String ends, String location) {
        public Event(UUID owner, String status, String starts) {
            this(owner,status,starts,null,"");
        }
        public String version() {
            return String.join("\n",status,starts,Objects.toString(ends,""),location);
        }
    }
    public final Map<UUID, Item> items = new LinkedHashMap<>();
    public final Map<UUID, Member> members = new LinkedHashMap<>();
    public final Map<UUID, Event> events = new LinkedHashMap<>();
    public final Set<UUID> tasks = new HashSet<>();
}
