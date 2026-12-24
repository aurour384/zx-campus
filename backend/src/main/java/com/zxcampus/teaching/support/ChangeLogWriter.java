package com.zxcampus.teaching.support;

import com.zxcampus.teaching.entity.TeachingChangeLogEntity;
import com.zxcampus.teaching.mapper.TeachingChangeLogMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;

/** 更正追溯：原值、现值、原因、处理人各写一行，旧值不覆盖。 */
@Component
public class ChangeLogWriter {

    private final TeachingChangeLogMapper changeLogMapper;

    public ChangeLogWriter(TeachingChangeLogMapper changeLogMapper) {
        this.changeLogMapper = changeLogMapper;
    }

    public void write(String objectType, Long objectId, String fieldCode,
            String beforeValue, String afterValue, String reason, Long operatorId) {
        TeachingChangeLogEntity log = new TeachingChangeLogEntity();
        log.setObjectType(objectType);
        log.setObjectId(objectId);
        log.setFieldCode(fieldCode);
        log.setBeforeValue(truncate(beforeValue));
        log.setAfterValue(truncate(afterValue));
        log.setReason(reason);
        log.setOperatorId(operatorId);
        log.setOperatedAt(LocalDateTime.now(ZoneOffset.UTC));
        changeLogMapper.insert(log);
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 500 ? value : value.substring(0, 500);
    }
}
