package com.claude.stack.zh.customersrv.service;

import com.claude.stack.zh.customersrv.model.AfterSalesTicket;
import com.claude.stack.zh.customersrv.model.Complaint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 售后处理引擎 — 退款/退货/换货/投诉全流程管理。
 *
 * <p>功能：
 * <ul>
 *   <li>售后工单 CRUD（退款/退货/换货/维修）</li>
 *   <li>工单状态流转（待处理→已同意→退款中→已完成）</li>
 *   <li>投诉管理（创建/分配/处理/满意度）</li>
 *   <li>售后统计分析</li>
 * </ul>
 */
public class AfterSalesHandler {

    private static final Logger log = LoggerFactory.getLogger(AfterSalesHandler.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 工单存储: ticketId → AfterSalesTicket */
    private final Map<String, AfterSalesTicket> tickets = new ConcurrentHashMap<>();

    /** 投诉存储: complaintId → Complaint */
    private final Map<String, Complaint> complaints = new ConcurrentHashMap<>();

    private int ticketSeq = 1;
    private int complaintSeq = 1;

    // ══════════════════════════════════════════════════════════
    //  售后工单管理
    // ══════════════════════════════════════════════════════════

    /**
     * 创建售后工单。
     */
    public AfterSalesTicket createTicket(String platform, String orderId, String type,
                                          String reason, double refundAmount,
                                          String productName, int quantity, String buyerRemark) {
        String ticketId = "AS" + String.format("%06d", ticketSeq++);
        AfterSalesTicket ticket = new AfterSalesTicket();
        ticket.setTicketId(ticketId);
        ticket.setPlatform(platform != null ? platform : "");
        ticket.setOrderId(orderId);
        ticket.setType(type != null ? type.toUpperCase() : "REFUND");
        ticket.setReason(reason != null ? reason.toUpperCase() : "OTHER");
        ticket.setStatus("PENDING");
        ticket.setRefundAmount(refundAmount);
        ticket.setProductName(productName);
        ticket.setQuantity(quantity > 0 ? quantity : 1);
        ticket.setBuyerRemark(buyerRemark);
        ticket.setCreateTime(now());
        ticket.setUpdateTime(now());
        ticket.setTimeline(List.of(now() + " 工单创建，等待处理"));

        tickets.put(ticketId, ticket);
        log.info("售后工单已创建: {} - {} {}", ticketId, type, orderId);
        return ticket;
    }

    /**
     * 查询售后工单。
     */
    public AfterSalesTicket getTicket(String ticketId) {
        return tickets.get(ticketId);
    }

    /**
     * 按条件查询工单列表。
     */
    public List<AfterSalesTicket> queryTickets(String platform, String status,
                                                String type, String orderId) {
        return tickets.values().stream()
                .filter(t -> platform == null || platform.isEmpty() || platform.equalsIgnoreCase(t.getPlatform()))
                .filter(t -> status == null || status.isEmpty() || status.equalsIgnoreCase(t.getStatus()))
                .filter(t -> type == null || type.isEmpty() || type.equalsIgnoreCase(t.getType()))
                .filter(t -> orderId == null || orderId.isEmpty() || orderId.equals(t.getOrderId()))
                .sorted(Comparator.comparing(AfterSalesTicket::getCreateTime).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 审核工单（同意/拒绝）。
     */
    public String processTicket(String ticketId, boolean approved, String sellerReply) {
        AfterSalesTicket ticket = tickets.get(ticketId);
        if (ticket == null) return "工单不存在: " + ticketId;

        if ("COMPLETED".equals(ticket.getStatus()) || "CANCELLED".equals(ticket.getStatus())) {
            return "工单已结束，无法操作: " + ticketId;
        }

        ticket.setStatus(approved ? "APPROVED" : "REJECTED");
        ticket.setSellerReply(sellerReply);
        ticket.setUpdateTime(now());

        List<String> timeline = new ArrayList<>(ticket.getTimeline());
        if (approved) {
            timeline.add(now() + " 卖家同意售后: " + sellerReply);
            // 退货退款 → 等待买家寄回
            if ("RETURN".equals(ticket.getType())) {
                timeline.add(now() + " 等待买家寄回商品");
            }
            // 仅退款 → 进入退款流程
            if ("REFUND".equals(ticket.getType())) {
                ticket.setStatus("REFUNDING");
                timeline.add(now() + " 退款处理中，预计1-5个工作日到账");
            }
        } else {
            timeline.add(now() + " 卖家拒绝售后: " + sellerReply);
        }
        ticket.setTimeline(timeline);

        return approved
                ? "工单 " + ticketId + " 已同意。" + (sellerReply != null ? " 意见: " + sellerReply : "")
                : "工单 " + ticketId + " 已拒绝。" + (sellerReply != null ? " 原因: " + sellerReply : "");
    }

    /**
     * 确认退货物流（买家填写退货单号）。
     */
    public String confirmReturn(String ticketId, String trackingNo) {
        AfterSalesTicket ticket = tickets.get(ticketId);
        if (ticket == null) return "工单不存在: " + ticketId;
        if (!"APPROVED".equals(ticket.getStatus())) return "工单状态不允许填写退货物流: " + ticketId;

        ticket.setReturnTrackingNo(trackingNo);
        ticket.setStatus("REFUNDING");
        ticket.setUpdateTime(now());

        List<String> timeline = new ArrayList<>(ticket.getTimeline());
        timeline.add(now() + " 买家已寄回，物流单号: " + trackingNo);
        timeline.add(now() + " 等待卖家确认收货");
        ticket.setTimeline(timeline);

        return "退货物流已更新: " + trackingNo + "，等待卖家确认收货后退款。";
    }

    /**
     * 确认收货并完成退款。
     */
    public String completeRefund(String ticketId) {
        AfterSalesTicket ticket = tickets.get(ticketId);
        if (ticket == null) return "工单不存在: " + ticketId;
        if (!"REFUNDING".equals(ticket.getStatus())) return "工单不在退款中状态: " + ticketId;

        ticket.setStatus("COMPLETED");
        ticket.setUpdateTime(now());

        List<String> timeline = new ArrayList<>(ticket.getTimeline());
        timeline.add(now() + " 退款完成，¥" + String.format("%.2f", ticket.getRefundAmount()) + " 已退回");
        ticket.setTimeline(timeline);

        return "工单 " + ticketId + " 退款完成，¥" + String.format("%.2f", ticket.getRefundAmount())
                + " 已退回买家账户。";
    }

    /**
     * 取消工单。
     */
    public String cancelTicket(String ticketId) {
        AfterSalesTicket ticket = tickets.get(ticketId);
        if (ticket == null) return "工单不存在: " + ticketId;

        ticket.setStatus("CANCELLED");
        ticket.setUpdateTime(now());

        List<String> timeline = new ArrayList<>(ticket.getTimeline());
        timeline.add(now() + " 工单已取消");
        ticket.setTimeline(timeline);

        return "工单 " + ticketId + " 已取消。";
    }

    /**
     * 售后统计。
     */
    public Map<String, Object> getTicketStats(String platform) {
        Map<String, Object> stats = new LinkedHashMap<>();
        List<AfterSalesTicket> filtered = tickets.values().stream()
                .filter(t -> platform == null || platform.isEmpty() || platform.equalsIgnoreCase(t.getPlatform()))
                .toList();

        stats.put("总工单数", filtered.size());
        stats.put("待处理", filtered.stream().filter(t -> "PENDING".equals(t.getStatus())).count());
        stats.put("已同意", filtered.stream().filter(t -> "APPROVED".equals(t.getStatus())).count());
        stats.put("退款中", filtered.stream().filter(t -> "REFUNDING".equals(t.getStatus())).count());
        stats.put("已完成", filtered.stream().filter(t -> "COMPLETED".equals(t.getStatus())).count());
        stats.put("已拒绝", filtered.stream().filter(t -> "REJECTED".equals(t.getStatus())).count());
        stats.put("已取消", filtered.stream().filter(t -> "CANCELLED".equals(t.getStatus())).count());

        double totalRefund = filtered.stream()
                .filter(t -> "COMPLETED".equals(t.getStatus()))
                .mapToDouble(AfterSalesTicket::getRefundAmount).sum();
        stats.put("累计退款金额", "¥" + String.format("%.2f", totalRefund));

        return stats;
    }

    // ══════════════════════════════════════════════════════════
    //  投诉管理
    // ══════════════════════════════════════════════════════════

    /**
     * 创建投诉。
     */
    public Complaint createComplaint(String platform, String orderId, String type,
                                      String level, String description) {
        String complaintId = "CP" + String.format("%06d", complaintSeq++);
        Complaint complaint = new Complaint();
        complaint.setComplaintId(complaintId);
        complaint.setPlatform(platform != null ? platform : "");
        complaint.setOrderId(orderId);
        complaint.setType(type != null ? type.toUpperCase() : "OTHER");
        complaint.setLevel(level != null ? level.toUpperCase() : "MEDIUM");
        complaint.setStatus("PENDING");
        complaint.setDescription(description);
        complaint.setCreateTime(now());

        complaints.put(complaintId, complaint);
        log.info("投诉已创建: {} - {} {}", complaintId, type, orderId);
        return complaint;
    }

    /**
     * 查询投诉。
     */
    public Complaint getComplaint(String complaintId) {
        return complaints.get(complaintId);
    }

    /**
     * 查询投诉列表。
     */
    public List<Complaint> queryComplaints(String platform, String status) {
        return complaints.values().stream()
                .filter(c -> platform == null || platform.isEmpty() || platform.equalsIgnoreCase(c.getPlatform()))
                .filter(c -> status == null || status.isEmpty() || status.equalsIgnoreCase(c.getStatus()))
                .sorted(Comparator.comparing(Complaint::getCreateTime).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 处理投诉（填写处理方案）。
     */
    public String resolveComplaint(String complaintId, String handler,
                                    String resolution, int satisfaction) {
        Complaint complaint = complaints.get(complaintId);
        if (complaint == null) return "投诉不存在: " + complaintId;

        complaint.setHandler(handler);
        complaint.setResolution(resolution);
        complaint.setStatus("RESOLVED");
        complaint.setResolveTime(now());
        if (satisfaction > 0 && satisfaction <= 5) {
            complaint.setSatisfaction(satisfaction);
        }

        return "投诉 " + complaintId + " 已处理。\n方案: " + resolution
                + (satisfaction > 0 ? "\n满意度: " + "★".repeat(satisfaction) : "");
    }

    // ── 工具方法 ──────────────────────────────────────────────

    private String now() {
        return LocalDateTime.now().format(TIME_FMT);
    }
}
