package com.codingshuttle.linkedInProject.uploader_service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"uploader.provider=s3",
		"aws.region=ap-south-1",
		"aws.s3.bucket-name=test-bucket",
		"eureka.client.enabled=false"
})
class UploaderServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
