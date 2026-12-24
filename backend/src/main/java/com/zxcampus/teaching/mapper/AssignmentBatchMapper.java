package com.zxcampus.teaching.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AssignmentBatchMapper extends BaseMapper<AssignmentBatchEntity> {

    /** 取当日已有的最大业务号，序列由调用方 +1；并发冲突由唯一键 uk_batch_no 兜底。 */
    @Select("SELECT MAX(batch_no) FROM assignment_batch WHERE batch_no LIKE CONCAT(#{prefix}, '%')")
    String findMaxBatchNo(@Param("prefix") String prefix);
}
