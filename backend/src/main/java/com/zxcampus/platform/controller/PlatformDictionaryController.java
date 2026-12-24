package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.DictionaryItemRequest;
import com.zxcampus.platform.dto.DictionaryItemUpdateRequest;
import com.zxcampus.platform.dto.DictionaryItemView;
import com.zxcampus.platform.dto.DictionaryTypeRequest;
import com.zxcampus.platform.dto.DictionaryTypeUpdateRequest;
import com.zxcampus.platform.dto.DictionaryTypeView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformDictionaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "platform-字典参数", description = "丁03 · SYS04 字典类型/选项与停用项管理")
public class PlatformDictionaryController {

    private final PlatformDictionaryService service;

    public PlatformDictionaryController(PlatformDictionaryService service) {
        this.service = service;
    }

    @GetMapping("/dictionary-types")
    @Operation(summary = "字典类型列表（含停用项）")
    public List<DictionaryTypeView> listTypes(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listTypes(principal);
    }

    @PostMapping("/dictionary-types")
    @Operation(summary = "新建字典类型；编码唯一且创建后不可改写")
    public ResponseEntity<DictionaryTypeView> createType(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody DictionaryTypeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createType(principal, request));
    }

    @PutMapping("/dictionary-types/{typeId}")
    @Operation(summary = "编辑字典类型名称、状态与排序；类型编码不可改写")
    public DictionaryTypeView updateType(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String typeId,
            @Valid @RequestBody DictionaryTypeUpdateRequest request) {
        return service.updateType(principal, typeId, request);
    }

    @GetMapping("/dictionary-types/{typeId}/items")
    @Operation(summary = "某类型下的选项；activeOnly=true 时不返回停用项")
    public List<DictionaryItemView> listItems(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String typeId,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return service.listItems(principal, typeId, activeOnly);
    }

    @PostMapping("/dictionary-types/{typeId}/items")
    @Operation(summary = "新增字典选项；停用类型不可新增，编码/存储值不可重复")
    public ResponseEntity<DictionaryItemView> createItem(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String typeId,
            @Valid @RequestBody DictionaryItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createItem(principal, typeId, request));
    }

    @PutMapping("/dictionary-items/{itemId}")
    @Operation(summary = "编辑选项名称、状态与排序；编码与存储值不可改写")
    public DictionaryItemView updateItem(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String itemId,
            @Valid @RequestBody DictionaryItemUpdateRequest request) {
        return service.updateItem(principal, itemId, request);
    }
}
