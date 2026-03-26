
package com.example.smartsheetui.config;

import com.smartsheet.api.Smartsheet;
import com.smartsheet.api.SmartsheetFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SmartsheetConfig {

    /** Optional global PAT client. Only created if smartsheet.access-token or SMARTSHEET_ACCESS_TOKEN is set. */
    @Bean
    @ConditionalOnProperty(prefix = "smartsheet", name = "access-token")
    public Smartsheet smartsheetClient(@Value("${smartsheet.access-token}") String token) {
        return SmartsheetFactory.createDefaultClient(token);
    }
}
