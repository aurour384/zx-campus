-- 丙06（D3）：转写与评价分别记录来源是否为模拟，便于真实转写（simulated=false）留证
ALTER TABLE insight_recording_evaluation
    ADD COLUMN transcript_simulated TINYINT(1) NULL COMMENT '转写来源：1=模拟，0=真实，NULL=未转写' AFTER transcript_error;

UPDATE insight_recording_evaluation
SET transcript_simulated = simulated
WHERE transcript_text IS NOT NULL;
