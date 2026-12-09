package phystechsreda.repository.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.GoodListing;
import phystechsreda.support.TestDatabase;
import phystechsreda.support.TestUsers;

class JdbcGoodsRepositoryTest {
    private final UUID seller = TestUsers.id(1);
    private final UUID other = TestUsers.id(2);
    private final GoodListing.Details kettle = new GoodListing.Details("Чайник", "Электрический", "Техника",
            "Новая", new BigDecimal("500.00"));
    private JdbcGoodsRepository goods;

    @BeforeEach
    void prepareDatabase() {
        DataSource source = TestDatabase.source();
        TestDatabase.insert(source, TestUsers.user(1));
        TestDatabase.insert(source, TestUsers.user(2));
        goods = new JdbcGoodsRepository(source);
    }

    @Test
    void createdListingIsDraft() {
        GoodListing listing = goods.create(seller, kettle);

        assertNotNull(listing.id());
        assertNotNull(listing.createdAt());
        assertEquals(seller, listing.sellerId());
        assertEquals(kettle, listing.details());
        assertEquals(ListingStatus.DRAFT, listing.status());
    }

    @Test
    void listingIsFoundById() {
        GoodListing listing = goods.create(seller, kettle);

        assertEquals(listing, goods.findById(listing.id()).orElseThrow());
    }

    @Test
    void unknownIdFindsNothing() {
        assertTrue(goods.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void listingsAreFoundByAuthor() {
        goods.create(seller, kettle);
        goods.create(other, kettle);

        assertEquals(1, goods.findByAuthor(seller).size());
    }

    @Test
    void draftIsNotVisible() {
        goods.create(seller, kettle);

        assertTrue(goods.findVisible(10, 0).isEmpty());
    }

    @Test
    void publishedListingIsVisible() {
        GoodListing listing = goods.create(seller, kettle);

        assertTrue(goods.publish(listing.id(), seller));

        assertEquals(ListingStatus.PUBLISHED, goods.findVisible(10, 0).getFirst().status());
    }

    @Test
    void listingIsPublishedOnlyOnce() {
        GoodListing listing = goods.create(seller, kettle);
        goods.publish(listing.id(), seller);

        assertFalse(goods.publish(listing.id(), seller));
    }

    @Test
    void otherUserCannotPublish() {
        GoodListing listing = goods.create(seller, kettle);

        assertFalse(goods.publish(listing.id(), other));
    }

    @Test
    void updateChangesDetails() {
        GoodListing listing = goods.create(seller, kettle);
        GoodListing.Details chair = new GoodListing.Details("Стул", "Деревянный", "Мебель", "Хорошее", null);

        GoodListing updated = goods.update(listing.id(), seller, chair).orElseThrow();

        assertEquals(chair, updated.details());
    }

    @Test
    void withdrawnListingIsArchived() {
        GoodListing listing = goods.create(seller, kettle);

        assertTrue(goods.withdraw(listing.id(), seller));

        assertEquals(ListingStatus.ARCHIVED, goods.findById(listing.id()).orElseThrow().status());
        assertTrue(goods.update(listing.id(), seller, kettle).isEmpty());
    }

    @Test
    void hiddenListingLeavesCatalog() {
        GoodListing listing = goods.create(seller, kettle);
        goods.publish(listing.id(), seller);

        assertTrue(goods.hide(listing.id(), "Обман"));

        assertTrue(goods.findVisible(10, 0).isEmpty());
        assertEquals(1, goods.findHidden().size());
    }

    @Test
    void restoredListingReturnsToCatalog() {
        GoodListing listing = goods.create(seller, kettle);
        goods.publish(listing.id(), seller);
        goods.hide(listing.id(), "Обман");

        assertTrue(goods.restore(listing.id()));

        assertEquals(1, goods.findVisible(10, 0).size());
    }
}
