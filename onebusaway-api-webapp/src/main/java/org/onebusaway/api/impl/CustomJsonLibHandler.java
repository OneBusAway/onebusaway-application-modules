/**
 * Copyright (C) 2011 Brian Ferris <bdferris@onebusaway.org>
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.onebusaway.api.impl;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.*;
import com.opensymphony.xwork2.ActionInvocation;
import com.opensymphony.xwork2.inject.Inject;
import org.apache.struts2.ServletActionContext;
import org.apache.struts2.rest.handler.AbstractContentTypeHandler;
import org.onebusaway.api.model.ResponseBean;
import org.onebusaway.api.serializers.json.CustomSerializerProvider;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.regex.Pattern;


public class CustomJsonLibHandler extends AbstractContentTypeHandler {

        /**
         * A function name as JSONP clients generate them: identifiers joined
         * by dots, with array indexes, such as angular.callbacks._0 or a[1].
         */
        private static final Pattern CALLBACK = Pattern.compile(
                        "[A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*|\\[\\d+\\])*");

        /** Matching a long name could overflow the stack. */
        private static final int MAX_CALLBACK_LENGTH = 200;

        /**
         * Configured once: an ObjectMapper is safe to share between threads
         * only while its configuration is left alone, and it caches the
         * serializers it builds on its serializer provider.
         */
        private final ObjectMapper mapper = createMapper();

        private static ObjectMapper createMapper() {
                ObjectMapper mapper = new ObjectMapper();
                mapper.setSerializerProvider(new CustomSerializerProvider());
                mapper.configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true);
                mapper.configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
                mapper.configure(SerializationFeature.WRITE_NULL_MAP_VALUES, false);
                mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
                return mapper;
        }

        ObjectMapper mapper() {
                return mapper;
        }

        public void toObject(ActionInvocation invocation, Reader in, Object target) throws IOException {
                ObjectReader or = this.mapper.readerForUpdating(target);
                or.readValue(in);
        }

        public String fromObject(ActionInvocation invocation, Object obj, String resultCode, Writer stream) throws IOException {
                String callback = getCallback();
                return fromObject(invocation, obj, resultCode, stream, callback);
        }

        public String fromObject(ActionInvocation invocation, Object obj, String resultCode, Writer stream, String callback) throws IOException {
                boolean isText = false;
                String value = null;
                if (obj != null && obj instanceof ResponseBean) {
                        // check if serialization already occurred as with SIRI calls
                        ResponseBean bean = (ResponseBean) obj;
                        isText = bean.isString();
                        if (isText && bean.getData() != null) {
                                value = bean.getData().toString();
                        }
                }
                if (obj != null && !isText) {
                        value = mapper.writeValueAsString(obj);
                }
                if (value != null && callback != null) {
                        stream.write(callback + "(" + value + ")");
                }
                else {
                        stream.write(value);
                }

                return null;
        }

        /**
         * The JSONP callback asked for, or null for plain JSON. The callback is
         * written into the response as script, so anything but a function name
         * is ignored.
         */
        public String getCallback(){
                String callback = null;
                HttpServletRequest req = ServletActionContext.getRequest();
                if (req != null) {
                        callback = req.getParameter("callback");
                }
                return isFunctionName(callback) ? callback : null;
        }

        private static boolean isFunctionName(String callback) {
                return callback != null && callback.length() <= MAX_CALLBACK_LENGTH
                                && CALLBACK.matcher(callback).matches();
        }

        public String getContentType() {
                String callback = getCallback();
                if(callback != null){
                        return "application/javascript";
                }
                return "application/json";
        }

        public String getExtension() {
                return "json";
        }

        @Inject("struts.i18n.encoding")
        public void setDefaultEncoding(String val) {
                /* nop - TODO: can this just be removed? */
        }
}
