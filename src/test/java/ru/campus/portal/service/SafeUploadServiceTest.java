package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class SafeUploadServiceTest {
    @Test void rejectsExecutableExtension() {
        SafeUploadService service=new SafeUploadService("target/test-uploads");
        ResponseStatusException ex=assertThrows(ResponseStatusException.class,()->service.store(new MockMultipartFile("file","payload.exe","application/octet-stream",new byte[]{1,2}),"submissions"));
        assertEquals(HttpStatus.BAD_REQUEST,ex.getStatusCode());
    }
    @Test void rejectsFileLargerThanTenMegabytes() {
        SafeUploadService service=new SafeUploadService("target/test-uploads");byte[] tooLarge=new byte[(int)SafeUploadService.MAX_BYTES+1];org.springframework.web.multipart.MultipartFile file=new MockMultipartFile("file","report.pdf","application/pdf",tooLarge);
        ResponseStatusException ex=assertThrows(ResponseStatusException.class,()->service.store(file,"submissions"));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE,ex.getStatusCode());
    }
}
