package com.secondlife.secondlife.enums;

public enum ChatSafetyViolationCode {
    PHONE_NUMBER_DETECTED(
            "Phát hiện dấu hiệu chia sẻ số điện thoại",
            "Tin nhắn chứa số điện thoại hoặc chuỗi số/chữ ngụy trang số điện thoại. Vui lòng không trao đổi thông tin liên lạc cá nhân ngoài SecondLife."
    ),
    BANK_ACCOUNT_DETECTED(
            "Phát hiện dấu hiệu chia sẻ số tài khoản / chuyển khoản ngoài",
            "Tin nhắn chứa số tài khoản ngân hàng hoặc yêu cầu chuyển khoản trực tiếp. Mọi thanh toán cần thực hiện qua Quỹ bảo lãnh Escrow của SecondLife để được bảo vệ."
    ),
    SOCIAL_LINK_OR_HANDLE_DETECTED(
            "Phát hiện liên kết ngoài hoặc mạng xã hội",
            "Tin nhắn chứa đường dẫn website ngoài, email hoặc tài khoản mạng xã hội (Zalo, Facebook, Telegram...). Vui lòng chỉ trao đổi trực tiếp trong khung chat SecondLife."
    ),
    OFF_PLATFORM_TRANSACTION_INTENT(
            "Phát hiện dấu hiệu lôi kéo giao dịch ngoài nền tảng",
            "Tin nhắn có dấu hiệu đề nghị giao dịch, đặt cọc hoặc vận chuyển ngoài nền tảng SecondLife. Giao dịch ngoài sàn sẽ không được bảo vệ bởi Escrow và kiểm định."
    ),
    SPLIT_MESSAGE_BYPASS(
            "Phát hiện chia nhỏ thông tin liên lạc qua nhiều tin nhắn",
            "Hệ thống phát hiện các tin nhắn liên tiếp của bạn đang ghép thành số điện thoại hoặc số tài khoản ngân hàng. Vui lòng không tách nhỏ thông tin liên lạc để giao dịch ngoài sàn."
    ),
    USER_TEMPORARILY_MUTED(
            "Tài khoản đang tạm khóa gửi tin nhắn",
            "Bạn đã vi phạm quy tắc an toàn chat nhiều lần liên tiếp nên tạm thời chưa thể gửi tin nhắn. Vui lòng chờ hết thời gian tạm khóa."
    );

    private final String titleVi;
    private final String defaultMessageVi;

    ChatSafetyViolationCode(String titleVi, String defaultMessageVi) {
        this.titleVi = titleVi;
        this.defaultMessageVi = defaultMessageVi;
    }

    public String getTitleVi() {
        return titleVi;
    }

    public String getDefaultMessageVi() {
        return defaultMessageVi;
    }
}
