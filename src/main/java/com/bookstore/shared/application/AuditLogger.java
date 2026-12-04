package com.bookstore.shared.application;

import java.util.Map;
import java.util.UUID;

/**
 * Ghi nhật ký thao tác nhạy cảm vào shared.audit_logs. Chạy trong giao dịch của bên gọi:
 * giao dịch hủy thì bản ghi cũng hủy, nên chỉ ghi các thao tác đã thành công.
 */
public interface AuditLogger {

    /** @param actorId người thực hiện, null nếu là hệ thống hoặc tự đăng ký */
    void log(UUID actorId, String action, String entity, String entityId, Map<String, Object> payload);
}
