package com.zxcampus.insight.dto;

/**
 * 比例按接收人数计算。接收人数为 0 时 percent 为 null，前端显示「暂无数据」。
 */
public record RateView(int numerator, int denominator, Double percent) {
}
