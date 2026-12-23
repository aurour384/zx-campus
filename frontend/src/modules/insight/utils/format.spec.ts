import { describe, expect, it } from 'vitest';
import { formatDateTime, formatMinutes, formatPercent, formatRateDetail } from './format';

describe('formatPercent', () => {
  it('显示整百分比', () => {
    expect(formatPercent({ numerator: 16, denominator: 20, percent: 80 })).toBe('80%');
    expect(formatPercent({ numerator: 12, denominator: 20, percent: 60 })).toBe('60%');
  });

  it('保留一位小数', () => {
    expect(formatPercent({ numerator: 1, denominator: 3, percent: 33.3 })).toBe('33.3%');
  });

  it('接收人数为 0 时显示暂无数据', () => {
    expect(formatPercent({ numerator: 0, denominator: 0, percent: null })).toBe('暂无数据');
    expect(formatPercent(null)).toBe('暂无数据');
  });
});

describe('formatRateDetail', () => {
  it('显示分子与分母', () => {
    expect(formatRateDetail({ numerator: 16, denominator: 20, percent: 80 })).toBe('16 / 20 人');
  });

  it('分母为 0 时说明暂无接收人', () => {
    expect(formatRateDetail({ numerator: 0, denominator: 0, percent: null })).toBe('暂无接收人');
  });
});

describe('formatMinutes', () => {
  it('不足一小时显示分钟', () => {
    expect(formatMinutes(45)).toBe('45 分钟');
  });

  it('达到一小时显示一位小数的小时', () => {
    expect(formatMinutes(216)).toBe('3.6 小时');
    expect(formatMinutes(60)).toBe('1.0 小时');
  });

  it('无数据时显示暂无数据', () => {
    expect(formatMinutes(null)).toBe('暂无数据');
  });
});

describe('formatDateTime', () => {
  it('同年列表显示月日与时分', () => {
    expect(formatDateTime('2026-12-23T14:10:00+08:00')).toBe('12-23 14:10');
  });

  it('完整模式显示年月日与时分', () => {
    expect(formatDateTime('2026-12-26T18:00:00+08:00', true)).toBe('2026-12-26 18:00');
  });

  it('空值显示短横线', () => {
    expect(formatDateTime(null)).toBe('—');
    expect(formatDateTime('not-a-date')).toBe('—');
  });
});
