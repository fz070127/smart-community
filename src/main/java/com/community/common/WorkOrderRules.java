package com.community.common;

/** 0 pending, 1 accepted, 2 awaiting resident confirmation, 3 closed. */
public final class WorkOrderRules {
    private WorkOrderRules() {}
    public static void handle(int from, int to) {
        if (!((from == 0 && to == 1) || (from == 1 && (to == 1 || to == 2))))
            throw new BizException("请按未受理、已受理、待确认的顺序处理工单");
    }
    public static void confirm(int from) {
        if (from != 2) throw new BizException("仅待确认工单可以确认或申请重新处理");
    }
}
