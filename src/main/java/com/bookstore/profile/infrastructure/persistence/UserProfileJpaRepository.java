package com.bookstore.profile.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface UserProfileJpaRepository extends JpaRepository<UserProfileJpaEntity, UUID> {
    Optional<UserProfileJpaEntity> findByAccountId(UUID accountId);

    /**
     * Bỏ cờ mặc định của mọi địa chỉ trong hồ sơ trước khi lưu. Chỉ mục duy nhất "một mặc định mỗi hồ sơ"
     * được kiểm tra ngay từng câu lệnh, mà Hibernate không đảm bảo thứ tự UPDATE giữa các dòng khi đổi
     * hoặc xóa địa chỉ mặc định. Bỏ cờ trước rồi để merge đặt lại cờ đúng thì không bao giờ có hai dòng cùng mặc định.
     * clearAutomatically để merge đọc lại trạng thái mới từ DB.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AddressJpaEntity a set a.defaultAddress = false where a.profile.id = :profileId and a.defaultAddress = true")
    int clearDefaults(@Param("profileId") UUID profileId);
}
