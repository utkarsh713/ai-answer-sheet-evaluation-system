package com.promote.upload;

import com.promote.common.PageOut;
import com.promote.security.AuthUser;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/exams")
@PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
public class UploadController {
    private final UploadService service;

    public UploadController(UploadService service) { this.service = service; }

    @GetMapping("/uploaded-records")
    @PreAuthorize("hasRole('ADMIN')")
    public UploadService.UploadedRecordsOut uploadedRecords(@AuthenticationPrincipal AuthUser me) {
        return service.listUploadedRecords(me);
    }

    @PostMapping(value = "/{eid}/question-paper", consumes = MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public UploadService.PaperOut uploadPaper(@PathVariable("eid") Long eid, @RequestParam("file") MultipartFile file, @AuthenticationPrincipal AuthUser me) {
        return service.uploadPaper(eid, me, file);
    }

    @GetMapping("/{eid}/question-paper/info")
    public UploadService.PaperInfoOut questionPaperInfo(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) {
        return service.paperInfo(eid, me);
    }

    @GetMapping("/{eid}/question-paper")
    public ResponseEntity<FileSystemResource> downloadPaper(@PathVariable("eid") Long eid, @AuthenticationPrincipal AuthUser me) {
        return file(service.paperFile(eid, me), null);
    }

    @PostMapping(value = "/{eid}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public UploadService.SubmissionOut uploadSubmission(@PathVariable("eid") Long eid, @RequestParam(name = "enrollment_no", required = false) String enrollmentNo,
                                                        @RequestParam("file") MultipartFile file, @AuthenticationPrincipal AuthUser me) {
        return service.uploadSubmission(eid, me, enrollmentNo, file);
    }

    @GetMapping("/{eid}/submissions")
    public PageOut<UploadService.SubmissionOut> list(@PathVariable("eid") Long eid, @RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size, @AuthenticationPrincipal AuthUser me) {
        return service.listSubmissions(eid, me, page, size);
    }

    @GetMapping("/{eid}/submissions/{sid}/file")
    public ResponseEntity<FileSystemResource> downloadSubmission(@PathVariable("eid") Long eid, @PathVariable("sid") Long sid, @AuthenticationPrincipal AuthUser me) {
        UploadService.FileRef f = service.submissionFile(eid, sid, me);
        return file(f.path(), f.mime());
    }

    private static ResponseEntity<FileSystemResource> file(java.nio.file.Path p, String mime) {
        String name = p.getFileName().toString();
        MediaType type = mime != null ? MediaType.parseMediaType(mime)
                : name.endsWith(".pdf") ? MediaType.APPLICATION_PDF : name.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + name + "\"").body(new FileSystemResource(p));
    }
}
