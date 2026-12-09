package com.stockpulse.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockpulse.advisor.ai.LlmJsonParser;
import com.stockpulse.common.PriceDirection;
import org.junit.jupiter.api.Test;

class LlmJsonParserTest {

    private final LlmJsonParser parser = new LlmJsonParser(new ObjectMapper());

    @Test
    void readsJsonWrappedInCodeFencesAndProse() {
        var node = parser.parseObject("Sure.\n```json\n{\"recommendedPrice\": \"$29.99\", \"direction\": \"increase\"}\n```");
        assertThat(parser.requireDecimal(node, "recommendedPrice")).isEqualByComparingTo("29.99");
        assertThat(parser.optionalEnum(node, "direction", PriceDirection.class)).isEqualTo(PriceDirection.INCREASE);
    }

    @Test
    void rejectsGarbageMissingFieldsAndFractionalQuantities() {
        assertThatThrownBy(() -> parser.parseObject("I cannot help with that"))
                .isInstanceOf(InvalidRecommendationException.class);
        assertThatThrownBy(() -> parser.parseObject("{\"a\": }"))
                .isInstanceOf(InvalidRecommendationException.class);
        var node = parser.parseObject("{\"recommendedQuantity\": 12.5}");
        assertThatThrownBy(() -> parser.requireInt(node, "recommendedQuantity")).hasMessageContaining("whole number");
        assertThatThrownBy(() -> parser.requireText(node, "reasoning")).hasMessageContaining("missing");
        assertThat(parser.requireInt(parser.parseObject("{\"q\": 150.0}"), "q")).isEqualTo(150);
    }
}
