import { http } from '@/api/http';
import type {
  CourseDraftReviewView,
  CourseDraftView,
  CoursePublicationView,
  CourseVersionRequest,
  CourseVersionCompareView,
  CourseVersionRevisionView,
  CourseVersionView,
  OutlineExportFilter,
  OutlineImportRequest,
  OutlineImportView,
  OutlineItemRequest,
  OutlineItemView,
} from '../types';

export async function fetchCourseVersions(): Promise<CourseVersionView[]> {
  const { data } = await http.get<CourseVersionView[]>('/academic/course-versions');
  return data;
}

export async function createCourseVersion(request: CourseVersionRequest): Promise<CourseVersionView> {
  const { data } = await http.post<CourseVersionView>('/academic/course-versions', request);
  return data;
}

export async function fetchOutlineItems(courseVersionId: string): Promise<OutlineItemView[]> {
  const { data } = await http.get<OutlineItemView[]>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/outline-items`,
  );
  return data;
}

export async function addOutlineItem(request: OutlineItemRequest): Promise<OutlineItemView> {
  const { data } = await http.post<OutlineItemView>(
    `/academic/course-versions/${encodeURIComponent(request.courseVersionId)}/outline-items`,
    request,
  );
  return data;
}

export async function importOutlineItems(
  courseVersionId: string,
  request: OutlineImportRequest,
): Promise<OutlineImportView> {
  const { data } = await http.post<OutlineImportView>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/outline-items/import`,
    request,
  );
  return data;
}

export async function exportOutlineItems(
  courseVersionId: string,
  filter: OutlineExportFilter,
): Promise<OutlineItemView[]> {
  const params = new URLSearchParams();
  if (filter.keyword?.trim()) params.set('keyword', filter.keyword.trim());
  if (filter.level) params.set('level', filter.level);
  if (filter.status) params.set('status', filter.status);
  if (filter.aiReviewed !== undefined) params.set('aiReviewed', String(filter.aiReviewed));
  const { data } = await http.get<OutlineItemView[]>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/outline-items/export?${params.toString()}`,
  );
  return data;
}

export async function publishCourseVersion(courseVersionId: string): Promise<CoursePublicationView> {
  const { data } = await http.post<CoursePublicationView>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/publish`,
  );
  return data;
}

export async function fetchPublication(courseVersionId: string): Promise<CoursePublicationView> {
  const { data } = await http.get<CoursePublicationView>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/publication`,
  );
  return data;
}

/** 甲03 换版：从已发布版本生成修订稿（DRAFT，编码如 4001-v2），旧版本与绑定旧版的班级不受影响。 */
export async function reviseCourseVersion(courseVersionId: string): Promise<CourseVersionRevisionView> {
  const { data } = await http.post<CourseVersionRevisionView>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/revisions`,
  );
  return data;
}

/** 甲03 换版对比：按名称路径对齐两个版本，给出增删改、移动与课时差异。 */
export async function compareCourseVersions(
  courseVersionId: string,
  withVersionId: string,
): Promise<CourseVersionCompareView> {
  const { data } = await http.get<CourseVersionCompareView>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/compare`,
    { params: { with: withVersionId } },
  );
  return data;
}

/** 甲07 课程草案：AI 生成目录草案，reviewed=false 不入正式稿。 */
export async function generateCourseDraft(courseVersionId: string): Promise<CourseDraftView> {
  const { data } = await http.post<CourseDraftView>('/academic/course-versions/drafts', {
    courseVersionId,
  });
  return data;
}

/** 甲07 人工核对后入稿：POST 条目 id 列表，全部核对（unreviewedCount=0）才允许整稿发布。 */
export async function reviewCourseDraft(
  courseVersionId: string,
  itemIds: string[],
): Promise<CourseDraftReviewView> {
  const { data } = await http.post<CourseDraftReviewView>(
    `/academic/course-versions/${encodeURIComponent(courseVersionId)}/draft-review`,
    { itemIds },
  );
  return data;
}
