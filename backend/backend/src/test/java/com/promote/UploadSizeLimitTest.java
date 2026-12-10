package com.promote;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "promote.max-upload-mb=1")
class UploadSizeLimitTest extends ApiTestBase {
    @Test void filesOverTheConfiguredLimitAreRejected() throws Exception {
        String admin = token("admin@t.edu"); int eid = createExam(admin, subject1, "100");
        byte[] big = new byte[1024 * 1024 + 10];
        byte[] head = "%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(head, 0, big, 0, head.length);
        mvc.perform(withToken(multipart("/api/v1/exams/" + eid + "/submissions").file(new MockMultipartFile("file", "big.pdf", "application/pdf", big)).param("enrollment_no", "BCA003"), admin))
                .andExpect(status().isPayloadTooLarge());
    }
}
