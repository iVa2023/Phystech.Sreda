package phystechsreda.service.goods;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import phystechsreda.model.goods.Marketplace.*;
import phystechsreda.repository.common.Database;
import phystechsreda.repository.goods.MarketplaceRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="GOODS_TEST_URL",matches=".+")
class GoodsPostgresTest {
    @Test void concurrentAcceptsAndReload() throws Exception {
        var source = Database.dataSource(System.getenv("GOODS_TEST_URL"),"postgres","");
        UUID seller = UUID.randomUUID(), first = UUID.randomUUID(), second = UUID.randomUUID();
        try (var c = source.getConnection(); var insert = c.prepareStatement("""
                INSERT INTO users(id,name,email,phone,password_hash,school,course)
                VALUES (?,'Test',?,?,'test','LFI',1)
                """)) {
            for (UUID id : new UUID[]{seller,first,second}) {
                insert.setObject(1,id);
                insert.setString(2,id + "@phystech.edu");
                insert.setString(3,String.format(java.util.Locale.ROOT,"+7%010d",Integer.toUnsignedLong(id.hashCode())));
                insert.executeUpdate();
            }
        }
        try {
            var repo = new MarketplaceRepository(source);
            var card = new Card("Книга","Новая","Книги","Новая",Offer.SALE,Terms.FREE,null,
                    BigDecimal.ONE,"book.png","2","1","101",0);
            UUID item = repo.transact(m -> {
                var catalog = new GoodsCatalog(m,seller,false,true,true,Clock.systemUTC());
                UUID id = catalog.saveCard(null,card);
                catalog.publish(id);
                return id;
            });
            UUID a = repo.transact(m -> new GoodsService(m,first,false,true,true,Clock.systemUTC())
                    .request(item,Action.BUY,null,null,null));
            UUID b = repo.transact(m -> new GoodsService(m,second,false,true,true,Clock.systemUTC())
                    .request(item,Action.BUY,null,null,null));
            var start = new CountDownLatch(1);
            try (var executor = Executors.newFixedThreadPool(2)) {
                var futures = new java.util.ArrayList<Future<Boolean>>();
                for (UUID id : new UUID[]{a,b}) futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        repo.transact(m -> {
                            new GoodsService(m,seller,false,true,true,Clock.systemUTC()).decide(id,true);
                            return null;
                        });
                        return true;
                    } catch (IllegalArgumentException rejected) { return false; }
                }));
                start.countDown();
                assertNotEquals(futures.get(0).get(15,TimeUnit.SECONDS),futures.get(1).get(15,TimeUnit.SECONDS));
            }
            var state = new MarketplaceRepository(source).transact(m -> m);
            var requests = state.items.get(item).requests.values();
            assertEquals(1,requests.stream().filter(r -> r.stage == Stage.APPROVED).count());
            assertEquals(1,requests.stream().filter(r -> r.stage == Stage.DECLINED).count());
            assertFalse(state.members.get(seller).messages.isEmpty());
            repo.transact(m -> {
                new GoodsService(m,first,true,true,true,Clock.systemUTC()).moderate(item,true,"Исправьте фото");
                return null;
            });
            repo.transact(m -> {
                var catalog = new GoodsCatalog(m,seller,false,true,true,Clock.systemUTC());
                catalog.correctPresentation(item,"","updated.png");
                catalog.resubmit(item);
                return null;
            });
            var corrected = new MarketplaceRepository(source).transact(m -> m.items.get(item));
            assertTrue(corrected.moderatorHidden && corrected.awaitingReview);
            assertEquals("updated.png",corrected.photo);
            assertEquals("book.png",corrected.hiddenCard.photo());
        } finally {
            try (var c = source.getConnection();
                 var del = c.prepareStatement("DELETE FROM goods WHERE seller_id=?");
                 var users = c.prepareStatement("DELETE FROM users WHERE id IN (?,?,?)")) {
                del.setObject(1,seller); del.executeUpdate();
                users.setObject(1,seller); users.setObject(2,first); users.setObject(3,second); users.executeUpdate();
            }
        }
    }
}
