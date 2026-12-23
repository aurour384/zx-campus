import type { RateView, StudentStatus } from '../types';

export const STATUS_LABELS: Record<StudentStatus, string> = {
  PENDING_SUBMIT: '待提交',
  PENDING_REVIEW: '待审核',
  RETURNED: '待修改',
  PASSED: '已通过',
};

export const STATUS_TAG_TYPES: Record<StudentStatus, 'info' | 'primary' | 'warning' | 'success'> = {
  PENDING_SUBMIT: 'info',
  PENDING_REVIEW: 'primary',
  RETURNED: 'warning',
  PASSED: 'success',
};

/** 接收人数为 0 时显示「暂无数据」，不显示 0% */
export function formatPercent(rate: RateView | null | undefined): string {
  if (!rate || rate.percent === null) {
    return '暂无数据';
  }
  const value = Number.isInteger(rate.percent) ? String(rate.percent) : rate.percent.toFixed(1);
  return `${value}%`;
}

export function formatRateDetail(rate: RateView | null | undefined): string {
  if (!rate || rate.denominator === 0) {
    return '暂无接收人';
  }
  return `${rate.numerator} / ${rate.denominator} 人`;
}

export function formatMinutes(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined) {
    return '暂无数据';
  }
  if (minutes < 60) {
    return `${minutes} 分钟`;
  }
  return `${(minutes / 60).toFixed(1)} 小时`;
}

/**
 * 后端时间戳为带时区的 ISO 8601（+08:00），这里按字符串中的当地时间展示，
 * 不做浏览器时区换算，避免不同设备显示不一致。
 */
export function formatDateTime(iso: string | null | undefined, full = false): string {
  if (!iso) {
    return '—';
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso);
  if (!match) {
    return '—';
  }
  const [, year, month, day, hour, minute] = match;
  return full ? `${year}-${month}-${day} ${hour}:${minute}` : `${month}-${day} ${hour}:${minute}`;
}
