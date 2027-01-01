package com.koinonia.api;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.module.SimpleModule;

/** What no text nor list of a person has, and only serves to look for errors. It is refused before anyone reads it. */
@Configuration
class JsonRules {
    @Bean
    JsonMapperBuilderCustomizer strictJson() {
        return mapper -> mapper.addModule(new SimpleModule("strict").addDeserializer(String.class, new Text()))
                .changeDefaultNullHandling(any -> JsonSetter.Value.construct(any.getValueNulls(), Nulls.FAIL));
    }

    /** The database cannot keep the null character, nor half of an emoji. */
    static boolean isStorable(String text) {
        for (int at = 0; at < text.length(); at++) {
            final char letter = text.charAt(at);
            if (letter == 0) {
                return false;
            }
            if (Character.isSurrogate(letter)) {
                if (!Character.isHighSurrogate(letter) || at + 1 == text.length()
                        || !Character.isLowSurrogate(text.charAt(at + 1))) {
                    return false;
                }
                at++;
            }
        }
        return true;
    }

    private static final class Text extends StringDeserializer {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            final String text = super.deserialize(parser, context);
            if (text != null && !isStorable(text)) {
                return (String) context.handleWeirdStringValue(String.class, "?", "It has characters of no writing");
            }
            return text;
        }
    }
}
