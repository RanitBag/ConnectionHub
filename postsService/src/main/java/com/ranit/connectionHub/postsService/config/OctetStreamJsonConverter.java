package com.ranit.connectionHub.postsService.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.AbstractJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;

import java.lang.reflect.Type;

/**
 * Lets {@code @RequestPart("post")} accept a JSON part that arrives as {@code application/octet-stream}.
 * <p>
 * Swagger UI (and Postman, unless the part's content type is set by hand) sends the non-file parts of a
 * multipart request without {@code Content-Type: application/json}, which Spring otherwise rejects with
 * 415 Unsupported Media Type. This converter only reads; it never writes responses.
 */
@Component
public class OctetStreamJsonConverter extends AbstractJackson2HttpMessageConverter {

    public OctetStreamJsonConverter(ObjectMapper objectMapper) {
        super(objectMapper, MediaType.APPLICATION_OCTET_STREAM);
    }

    @Override
    public boolean canWrite(Class<?> clazz, MediaType mediaType) {
        return false;
    }

    @Override
    public boolean canWrite(Type type, Class<?> clazz, MediaType mediaType) {
        return false;
    }

    @Override
    protected boolean canWrite(MediaType mediaType) {
        return false;
    }
}
