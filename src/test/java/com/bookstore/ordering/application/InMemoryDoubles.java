package com.bookstore.ordering.application;

import com.bookstore.catalog.BookQueryPort;
import com.bookstore.catalog.BookSnapshot;
import com.bookstore.inventory.OutOfStockException;
import com.bookstore.inventory.ReservationLine;
import com.bookstore.inventory.StockReservationPort;
import com.bookstore.ordering.domain.cart.Cart;
import com.bookstore.ordering.domain.cart.CartRepository;
import com.bookstore.ordering.domain.order.Order;
import com.bookstore.ordering.domain.order.OrderId;
import com.bookstore.ordering.domain.order.OrderNumber;
import com.bookstore.ordering.domain.order.OrderNumberGenerator;
import com.bookstore.ordering.domain.order.OrderRepository;
import com.bookstore.profile.AddressQueryPort;
import com.bookstore.profile.AddressSnapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** Bản giả trong bộ nhớ cho test application, không cần Spring hay DB. */
final class InMemoryDoubles {
    private InMemoryDoubles() {
    }

    static final class Carts implements CartRepository {
        final Map<UUID, Cart> byCustomer = new HashMap<>();

        public Optional<Cart> findByCustomerId(UUID customerId) {
            return Optional.ofNullable(byCustomer.get(customerId));
        }

        public void save(Cart cart) {
            byCustomer.put(cart.customerId(), cart);
        }
    }

    static final class Orders implements OrderRepository {
        final Map<OrderId, Order> byId = new HashMap<>();

        public Optional<Order> findById(OrderId id) {
            return Optional.ofNullable(byId.get(id));
        }

        public void save(Order order) {
            byId.put(order.id(), order);
        }
    }

    static final class Numbers implements OrderNumberGenerator {
        final AtomicLong seq = new AtomicLong();

        public OrderNumber next(Instant now) {
            return new OrderNumber("DH" + seq.incrementAndGet());
        }
    }

    static final class Books implements BookQueryPort {
        final Map<UUID, BookSnapshot> books = new HashMap<>();

        UUID add(String title, long price, boolean active) {
            var id = UUID.randomUUID();
            books.put(id, new BookSnapshot(id, title, title.toLowerCase().replace(' ', '-'), null, price, active));
            return id;
        }

        void changePrice(UUID id, long price) {
            var b = books.get(id);
            books.put(id, new BookSnapshot(id, b.title(), b.slug(), null, price, b.active()));
        }

        public Map<UUID, BookSnapshot> findByIds(Collection<UUID> ids) {
            var result = new HashMap<UUID, BookSnapshot>();
            ids.forEach(id -> { if (books.containsKey(id)) result.put(id, books.get(id)); });
            return result;
        }

        public boolean exists(UUID id) {
            return books.containsKey(id);
        }
    }

    static final class Stock implements StockReservationPort {
        final Map<UUID, Integer> available = new HashMap<>();
        final Map<UUID, List<ReservationLine>> reserved = new HashMap<>();
        final List<String> calls = new ArrayList<>();
        /** Giả lập người khác vừa mua hết: reserve ném lỗi dù kiểm tra trước thấy đủ. */
        UUID failOnReserve;

        public void reserve(UUID orderId, List<ReservationLine> lines) {
            if (failOnReserve != null) throw new OutOfStockException(failOnReserve, 1, 0);
            lines.forEach(l -> available.merge(l.bookId(), -l.quantity(), Integer::sum));
            reserved.put(orderId, lines);
            calls.add("reserve");
        }

        public void release(UUID orderId) { calls.add("release"); }
        public void commit(UUID orderId) { calls.add("commit"); }
        public void restock(UUID orderId) { calls.add("restock"); }

        public Map<UUID, Integer> availableQuantities(Collection<UUID> ids) {
            var result = new HashMap<UUID, Integer>();
            ids.forEach(id -> result.put(id, available.getOrDefault(id, 0)));
            return result;
        }
    }

    static final class Addresses implements AddressQueryPort {
        final UUID addressId = UUID.randomUUID();

        public Optional<AddressSnapshot> findAddress(UUID accountId, UUID id) {
            return listAddresses(accountId).stream().filter(a -> a.id().equals(id)).findFirst();
        }

        public List<AddressSnapshot> listAddresses(UUID accountId) {
            return List.of(new AddressSnapshot(addressId, "Nguyễn Văn A", "0905123456",
                    "Đà Nẵng", "Hải Châu", "Hải Châu 1", "12 Lê Duẩn", true));
        }
    }
}
