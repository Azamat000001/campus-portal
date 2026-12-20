package ru.campus.portal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AssignmentService;

@RestController @RequestMapping("/api/assignments")
public class AssignmentController {
    private final AssignmentService assignments;
    private final boolean filesEnabled;
    public AssignmentController(AssignmentService assignments, org.springframework.core.env.Environment environment) {
        this.assignments = assignments;
        this.filesEnabled = environment.matchesProfiles("demo & !prod & !production & !staging");
    }
    @GetMapping("/capabilities")
    public java.util.Map<String,Boolean> capabilities(){
        return java.util.Map.of("files", filesEnabled);
    }
    @GetMapping public Object list(@AuthenticationPrincipal PortalUserDetails user){return assignments.list(user);}
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public Object create(@RequestParam(required=false) @Positive Long courseId,
                         @RequestParam(required=false) @Positive Long offeringId,
                         @RequestParam(defaultValue="true") boolean published,
                         @RequestParam(defaultValue="true") boolean allowResubmission,
                         @RequestParam(defaultValue="100") @DecimalMin("0.01") @DecimalMax("100") @Digits(integer=3,fraction=2) java.math.BigDecimal maxScore,
                         @RequestParam @NotBlank @Size(max=180) String title,
                         @RequestParam(required=false) @Size(max=10000) String description,
                         @RequestParam OffsetDateTime dueAt,@RequestPart(required=false) MultipartFile material,
                         @AuthenticationPrincipal PortalUserDetails user){
        requireFiles();
        return java.util.Map.of("id",assignments.create(courseId,offeringId,published,allowResubmission,maxScore,title,description,dueAt,material,user));
    }
    @PutMapping("/{id}/publish")
    public Object publish(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user){
        requireFiles();
        assignments.publish(id,user);
        return java.util.Map.of("published",true);
    }
    private void requireFiles(){
        if(!filesEnabled) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    @PostMapping(value="/{id}/submit",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public Object submit(@PathVariable long id,@RequestPart MultipartFile file,@RequestParam(required=false) @Size(max=1000) String comment,@AuthenticationPrincipal PortalUserDetails user){requireFiles();return java.util.Map.of("id",assignments.submit(id,file,comment,user));}
    @GetMapping("/{id}/submissions") public Object submissions(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user){return assignments.submissions(id,user);}
    @PutMapping("/submissions/{id}/grade") public Object grade(@PathVariable long id,@Valid @RequestBody GradeRequest req,@AuthenticationPrincipal PortalUserDetails user){assignments.gradeSubmission(id,req.score(),req.comment(),user);return java.util.Map.of("graded",true);}
    @GetMapping("/{id}/material") public ResponseEntity<FileSystemResource> material(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user){requireFiles();return download(assignments.material(id,user));}
    @GetMapping("/submissions/{id}/file") public ResponseEntity<FileSystemResource> file(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user){requireFiles();return download(assignments.submissionFile(id,user));}
    private ResponseEntity<FileSystemResource> download(AssignmentService.Download f){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(f.mimeType())).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(f.name(),StandardCharsets.UTF_8).build().toString()).header("X-Content-Type-Options","nosniff").body(new FileSystemResource(f.path()));}
    public record GradeRequest(@NotNull @DecimalMin("0.0") @DecimalMax("100.0") Double score,@Size(max=1000) String comment){}
}
