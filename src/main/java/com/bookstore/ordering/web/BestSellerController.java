package com.bookstore.ordering.web;

import com.bookstore.ordering.application.BestSellerService;
import com.bookstore.ordering.application.BestSellerView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Công khai (Guest gọi được, nằm dưới GET /api/books/**): mục "Sách bán chạy" ở trang chủ. */
@RestController
@RequestMapping("/api/books/best-sellers")
class BestSellerController {
    private final BestSellerService bestSellers;

    BestSellerController(BestSellerService bestSellers) {
        this.bestSellers = bestSellers;
    }

    /** Nhiều nhất trước; {@code limit} 1..20 (mặc định 8); {@code days} bỏ trống là mọi thời gian. */
    @GetMapping
    List<BestSellerView> list(@RequestParam(defaultValue = "8") int limit, @RequestParam(required = false) Integer days) {
        return bestSellers.top(limit, days);
    }
}
