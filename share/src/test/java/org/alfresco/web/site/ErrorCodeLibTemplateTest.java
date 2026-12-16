/*
 * Copyright 2005 - 2026 Alfresco Software Limited.
 *
 * This file is part of the Alfresco software.
 * If the software was purchased under a paid Alfresco license, the terms of the paid license agreement will prevail.
 * Otherwise, the software is provided under the following open source license terms:
 *
 * Alfresco is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Alfresco is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Alfresco. If not, see <http://www.gnu.org/licenses/>.
 */
package org.alfresco.web.site;

import static org.junit.Assert.assertEquals;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.Map;

import freemarker.cache.ClassTemplateLoader;
import freemarker.template.Configuration;
import freemarker.template.Template;
import org.junit.Test;

/**
 * {@code errorcode.lib.ftl} extracts the numeric error code that starts a repository error message; the error pages
 * import it, so it must not fail on a message shorter than the code.
 */
public class ErrorCodeLibTemplateTest
{
    private static final String CALLER = "<#import \"errorcode.lib.ftl\" as codeLib />${codeLib.getErrorCode(message)}";

    @Test
    public void numericCodeIsExtracted() throws Exception
    {
        assertEquals("12345678", getErrorCode("12345678 Failed to execute script"));
    }

    @Test
    public void messageWithoutCodeGivesNoCode() throws Exception
    {
        assertEquals("", getErrorCode("Failed to execute script"));
    }

    @Test
    public void shortMessageGivesNoCode() throws Exception
    {
        assertEquals("", getErrorCode("Error"));
        assertEquals("", getErrorCode(""));
    }

    private String getErrorCode(String message) throws Exception
    {
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_31);
        configuration.setTemplateLoader(new ClassTemplateLoader(getClass(), "/alfresco/site-webscripts/org/alfresco"));
        Template template = new Template("caller", new StringReader(CALLER), configuration);
        StringWriter out = new StringWriter();
        template.process(Map.of("message", message), out);
        return out.toString();
    }
}
