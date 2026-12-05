package ru.mirea.concerthall.filter;

import org.junit.jupiter.api.Test;
import ru.mirea.concerthall.domain.RiskLevel;
import ru.mirea.concerthall.domain.EventRequestStatus;
import ru.mirea.concerthall.domain.EventType;
import ru.mirea.concerthall.error.BadRequestException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Проверяет русские и английские команды умного фильтра. */
class SmartFilterParserTest {
    private final SmartFilterParser parser = new SmartFilterParser();

    @Test
    void parsesMixedSmartQuery() {
        EventRequestFilter result = parser.parse("джаз organizer:оркестр type:CONCERT guests>250 equipment:да риск:высокий тег:лето");
        assertThat(result.freeText()).isEqualTo("джаз");
        assertThat(result.organizer()).isEqualTo("оркестр");
        assertThat(result.status()).isNull();
        assertThat(result.requiresEquipment()).isTrue();
        assertThat(result.risk()).isEqualTo(RiskLevel.HIGH);
        assertThat(result.tag()).isEqualTo("лето");
        assertThat(result.archived()).isFalse();
        assertThat(result.eventType()).isEqualTo(EventType.CONCERT);
        assertThat(result.guestCountConstraints()).hasSize(1);
    }

    @Test
    void supportsQuotedFreeTextAndStatus() {
        EventRequestFilter result = parser.parse("\"летний фестиваль\" status:approved archived:all");
        assertThat(result.freeText()).isEqualTo("летний фестиваль");
        assertThat(result.status()).isEqualTo(EventRequestStatus.APPROVED);
        assertThat(result.archived()).isNull();
    }

    @Test
    void rejectsOutOfRangeGuestCount() {
        assertThatThrownBy(() -> parser.parse("guests>1501"))
                .isInstanceOf(BadRequestException.class);
    }
}
