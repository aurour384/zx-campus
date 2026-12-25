import { http } from '@/api/http';
import type {
  BatchStatistics,
  BatchSummary,
  ImprovementPage,
  StudentDetail,
  StudentPage,
  StudentStatus,
} from '../types';

export interface StudentQuery {
  status?: StudentStatus;
  keyword?: string;
  page: number;
  pageSize: number;
}

export async function fetchBatches(): Promise<BatchSummary[]> {
  const { data } = await http.get<BatchSummary[]>('/insight/batches');
  return data;
}

export async function fetchBatchStatistics(batchId: string): Promise<BatchStatistics> {
  const { data } = await http.get<BatchStatistics>(
    `/insight/batches/${encodeURIComponent(batchId)}/statistics`,
  );
  return data;
}

export async function fetchBatchStudents(batchId: string, query: StudentQuery): Promise<StudentPage> {
  const { data } = await http.get<StudentPage>(
    `/insight/batches/${encodeURIComponent(batchId)}/students`,
    {
      params: {
        status: query.status,
        keyword: query.keyword || undefined,
        page: query.page,
        pageSize: query.pageSize,
      },
    },
  );
  return data;
}

export async function fetchStudentDetail(batchId: string, studentId: string): Promise<StudentDetail> {
  const { data } = await http.get<StudentDetail>(
    `/insight/batches/${encodeURIComponent(batchId)}/students/${encodeURIComponent(studentId)}`,
  );
  return data;
}

export interface ImprovementQuery {
  classId?: string;
  courseVersionId?: string;
  batchId?: string;
  page: number;
  pageSize: number;
}

/** 丙01 · A16 管理待办「改进」：丙02 未办结改进任务计数与名单（不含补交） */
export async function fetchImprovementTodos(query: ImprovementQuery): Promise<ImprovementPage> {
  const { data } = await http.get<ImprovementPage>('/insight/todos/improvements', {
    params: {
      classId: query.classId || undefined,
      courseVersionId: query.courseVersionId || undefined,
      batchId: query.batchId || undefined,
      page: query.page,
      pageSize: query.pageSize,
    },
  });
  return data;
}
