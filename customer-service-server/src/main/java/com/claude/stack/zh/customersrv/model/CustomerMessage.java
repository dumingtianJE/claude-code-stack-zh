package com.claude.stack.zh.customersrv.model;

/**
 * 客户消息模型。
 */
public class CustomerMessage {

    /** 消息 ID */
    private String messageId;

    /** 会话 ID */
    private String sessionId;

    /** 平台标识 */
    private String platform;

    /** 发送方: CUSTOMER(买家) / SELLER(卖家) / SYSTEM(系统) */
    private String sender;

    /** 消息内容 */
    private String content;

    /** 消息类型: TEXT / IMAGE / ORDER_CARD / SYSTEM */
    private String messageType;

    /** 发送时间 */
    private String sendTime;

    /** 是否已读 */
    private boolean read;

    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }
    public String getSendTime() { return sendTime; }
    public void setSendTime(String sendTime) { this.sendTime = sendTime; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }

    @Override
    public String toString() {
        String senderLabel = switch (sender != null ? sender : "") {
            case "CUSTOMER" -> "买家";
            case "SELLER" -> "客服";
            case "SYSTEM" -> "系统";
            default -> sender;
        };
        return "[" + sendTime + "] " + senderLabel + ": " + content;
    }
}
