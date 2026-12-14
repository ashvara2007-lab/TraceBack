package com.traceback.traceback.config;

import com.traceback.traceback.model.ItemCategory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;

import java.util.List;

@Configuration
public class MongoConfig {

    @Bean
    public MongoCustomConversions mongoCustomConversions() {
        return new MongoCustomConversions(List.of(new StringToItemCategoryConverter()));
    }

    @ReadingConverter
    static class StringToItemCategoryConverter implements Converter<String, ItemCategory> {
        @Override
        public ItemCategory convert(String source) {
            if (source == null || source.isBlank()) {
                return null;
            }
            try {
                return ItemCategory.fromValue(source);
            } catch (IllegalArgumentException ignored) {
                return ItemCategory.OTHER;
            }
        }
    }
}
