package com.bookstore;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BookstoreApplication {
    public static void main(String[] args) {
        // Chạy từ IDE/java -jar cũng dùng UTC: tên múi giờ cũ của hệ điều hành (vd Asia/Saigon) làm PostgreSQL từ chối kết nối
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(BookstoreApplication.class, args);
    }
}
