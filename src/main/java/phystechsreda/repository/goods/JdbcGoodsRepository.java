package phystechsreda.repository.goods;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.GoodListing;
import phystechsreda.repository.common.JdbcListingRepository;
import phystechsreda.repository.common.PublishableListingRepository;

public final class JdbcGoodsRepository
        extends JdbcListingRepository<GoodListing, GoodListing.Details>
        implements PublishableListingRepository<GoodListing, GoodListing.Details> {
    public JdbcGoodsRepository(DataSource source) {
        super(source, "goods", "seller_id", "title, description, category, condition, price",
                "?, ?, ?, ?, ?", "status = 'PUBLISHED'", "status <> 'ARCHIVED'", "ARCHIVED", "");
    }

    @Override
    public boolean publish(UUID id, UUID sellerId) {
        return changeStatus(id, sellerId, "PUBLISHED", "status = 'DRAFT'");
    }

    @Override
    protected int bindDetails(PreparedStatement statement, int first, GoodListing.Details details) throws SQLException {
        statement.setString(first, details.title());
        statement.setString(first + 1, details.description());
        statement.setString(first + 2, details.category());
        statement.setString(first + 3, details.condition());
        statement.setBigDecimal(first + 4, details.price());
        return first + 5;
    }

    @Override
    protected GoodListing read(ResultSet result) throws SQLException {
        var details = new GoodListing.Details(result.getString("title"), result.getString("description"),
                result.getString("category"), result.getString("condition"), result.getBigDecimal("price"));
        return new GoodListing(result.getObject("id", UUID.class), result.getObject("seller_id", UUID.class),
                details, ListingStatus.valueOf(result.getString("status")),
                result.getObject("created_at", OffsetDateTime.class));
    }
}
