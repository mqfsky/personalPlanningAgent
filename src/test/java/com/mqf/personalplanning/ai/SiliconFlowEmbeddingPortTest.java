package com.mqf.personalplanning.ai;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SiliconFlowEmbeddingPortTest {

    @Test
    void postsOpenAiCompatibleEmbeddingRequestAndParsesVector() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SiliconFlowEmbeddingPort port = new SiliconFlowEmbeddingPort(
                builder,
                "https://api.siliconflow.cn",
                "sf-test-key",
                "Qwen/Qwen3-Embedding-8B",
                1536
        );

        server.expect(requestTo("https://api.siliconflow.cn/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sf-test-key"))
                .andExpect(content().json("""
                        {
                          "model": "Qwen/Qwen3-Embedding-8B",
                          "input": "memory text",
                          "dimensions": 1536
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {
                              "embedding": [0.125, -0.5, 1.0]
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        assertThat(port.embed("memory text"))
                .containsExactly(0.125f, -0.5f, 1.0f);
        server.verify();
    }
}
