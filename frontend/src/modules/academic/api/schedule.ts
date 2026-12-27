import { http } from '@/api/http';
import type {
  RescheduleRecordView,
  SessionRequest,
  SessionRescheduleRequest,
  SessionView,
  TeacherAssignmentRequest,
  TeacherAssignmentView,
  TrainingPlanRequest,
  TrainingPlanView,
} from '../types';

export async function fetchTrainingPlans(classId?: string): Promise<TrainingPlanView[]> {
  const { data } = await http.get<TrainingPlanView[]>('/academic/training-plans', {
    params: classId ? { classId } : undefined,
  });
  return data;
}

export async function createTrainingPlan(request: TrainingPlanRequest): Promise<TrainingPlanView> {
  const { data } = await http.post<TrainingPlanView>('/academic/training-plans', request);
  return data;
}

export async function fetchAssignments(trainingPlanId: string): Promise<TeacherAssignmentView[]> {
  const { data } = await http.get<TeacherAssignmentView[]>(
    `/academic/training-plans/${encodeURIComponent(trainingPlanId)}/assignments`,
  );
  return data;
}

export async function assignTeacher(request: TeacherAssignmentRequest): Promise<TeacherAssignmentView> {
  const { data } = await http.post<TeacherAssignmentView>(
    `/academic/training-plans/${encodeURIComponent(request.trainingPlanId)}/assignments`,
    request,
  );
  return data;
}

export async function fetchSessions(classId?: string): Promise<SessionView[]> {
  const { data } = await http.get<SessionView[]>('/academic/sessions', {
    params: classId ? { classId } : undefined,
  });
  return data;
}

export async function createSession(request: SessionRequest): Promise<SessionView> {
  const { data } = await http.post<SessionView>('/academic/sessions', request);
  return data;
}

export async function rescheduleSession(
  sessionId: string,
  request: SessionRescheduleRequest,
): Promise<SessionView> {
  const { data } = await http.post<SessionView>(
    `/academic/sessions/${encodeURIComponent(sessionId)}/reschedule`,
    request,
  );
  return data;
}

export async function cancelSession(sessionId: string): Promise<SessionView> {
  const { data } = await http.post<SessionView>(
    `/academic/sessions/${encodeURIComponent(sessionId)}/cancel`,
  );
  return data;
}

export async function fetchSessionReschedules(sessionId: string): Promise<RescheduleRecordView[]> {
  const { data } = await http.get<RescheduleRecordView[]>(
    `/academic/sessions/${encodeURIComponent(sessionId)}/reschedules`,
  );
  return data;
}
