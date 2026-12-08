/*
 * Copyright 2005 - 2025 Alfresco Software Limited.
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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

/**
 * MNT-26045: the {@code htmlid} request argument must be HTML-escaped when it is used in an HTML attribute. {@code ?js_string} is only valid inside a JavaScript string literal; in an attribute it lets a double quote break out of the attribute.
 */
public class HtmlIdTemplateEscapingTest
{
    private static final String BASE = "/alfresco/site-webscripts/org/alfresco/components/";

    @Test
    public void guestMessageEscapesHtmlIdForHtmlAttribute() throws Exception
    {
        assertHtmlIdEscapedForAttribute(BASE + "guest/message.get.html.ftl");
    }

    @Test
    public void userProfileToolbarEscapesHtmlIdForHtmlAttribute() throws Exception
    {
        assertHtmlIdEscapedForAttribute(BASE + "profile/userprofiletoolbar.get.html.ftl");
    }

    private void assertHtmlIdEscapedForAttribute(String resource) throws Exception
    {
        String template = load(resource);
        assertTrue(resource + " must still use the htmlid argument", template.contains("args.htmlid"));
        assertFalse(resource + " must not use ?js_string for an htmlid that is rendered in an HTML attribute",
                template.matches("(?s).*<#assign\\s+el\\s*=\\s*args\\.htmlid\\?js_string.*"));
        assertTrue(resource + " must HTML-escape htmlid (?html or ?xhtml)",
                template.matches("(?s).*<#assign\\s+el\\s*=\\s*args\\.htmlid\\?(x?html).*"));
    }

    private String load(String resource) throws Exception
    {
        try (InputStream in = getClass().getResourceAsStream(resource))
        {
            assertNotNull("Template not found on classpath: " + resource, in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
