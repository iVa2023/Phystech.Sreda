package phystechsreda.model.tasks;

import java.math.BigDecimal;
import java.util.Set;
import phystechsreda.model.auth.User;
import phystechsreda.model.common.SkillTag;

public record Candidate(User user, BigDecimal rating, Set<SkillTag> skills) {
}
