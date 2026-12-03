/**
 * Shared kernel: các khối dựng DDD dùng chung (AggregateRoot, DomainEvent, DomainException...).
 * <p>
 * Khai báo OPEN để mọi module được dùng cả package con (shared.domain, shared.application...).
 * Mặc định Spring Modulith coi package con là nội bộ, nên nếu không có dòng này thì
 * {@code ModularityTests} sẽ báo vi phạm khi một aggregate kế thừa {@code AggregateRoot}.
 * Chỉ đặt vào đây thứ thực sự dùng chung và không chứa nghiệp vụ của module nào.
 */
@org.springframework.modulith.ApplicationModule(
        displayName = "Shared kernel",
        type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package com.bookstore.shared;
