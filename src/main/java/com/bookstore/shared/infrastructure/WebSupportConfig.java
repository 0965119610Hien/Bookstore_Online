package com.bookstore.shared.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;

/** Page ra JSON dạng { content, page: { number, size, totalElements, totalPages } } như FE đọc. */
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
class WebSupportConfig {
}
