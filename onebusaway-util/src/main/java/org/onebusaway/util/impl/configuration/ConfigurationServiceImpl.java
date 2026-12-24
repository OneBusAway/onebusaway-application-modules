/**
 * Copyright (C) 2015 Cambridge Systematics, Inc.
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
package org.onebusaway.util.impl.configuration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import javax.annotation.PostConstruct;

import org.apache.commons.lang.StringUtils;
import org.onebusaway.container.refresh.RefreshService;
import org.onebusaway.util.services.configuration.ConfigurationService;
import org.onebusaway.util.services.configuration.ConfigurationServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import com.google.gson.JsonObject;

public class ConfigurationServiceImpl implements ConfigurationService {

	private static Logger _log = LoggerFactory
			.getLogger(ConfigurationServiceImpl.class);

	private static final String AGENCY_COMPONENT = "agency_";

	@Autowired
	private ThreadPoolTaskScheduler _taskScheduler;

	private RefreshService _refreshService = null;

	private ConfigurationServiceClient _configurationServiceClient = null;

	private ConcurrentMap<String, String> _configurationKeyToValueMap = new ConcurrentHashMap<String, String>();

	private HashMap<String, Object> _localConfiguration = null;

	private HashMap<String, HashMap<String, String>> agencies;

	@Autowired
	public void setRefreshService(RefreshService refreshService) {
		this._refreshService = refreshService;
	}

	@Autowired
	public void setConfigurationServiceClient(ConfigurationServiceClient configServiceClient) {
		this._configurationServiceClient = configServiceClient;
	}

	@Autowired
	public void setTaskScheduler(ThreadPoolTaskScheduler taskScheduler) {
		this._taskScheduler = taskScheduler;
	}

	private void updateConfigurationMap(String configKey, String configValue) {
		if(!_configurationServiceClient.isLocal()){
		
			String currentValue = _configurationKeyToValueMap.get(configKey);
			_configurationKeyToValueMap.put(configKey, configValue);
	
			if (currentValue == null || !configValue.equals(currentValue)) {
				_log.info("Invoking refresh method for config key " + configKey);
	
				_refreshService.refresh(configKey);
			}
		}
	}

	public void refreshConfiguration() throws Exception {
		if(!_configurationServiceClient.isLocal()){
			List<JsonObject> configurationItems = _configurationServiceClient
					.getItemsForRequest("config", "list");
			if (configurationItems == null) {
				_log.warn("No configuration values are present!");
				return;
			}
			for (JsonObject configItem : configurationItems) {
				String configKey = configItem.get("key").getAsString();
				String configValue = configItem.get("value").getAsString();
	
				updateConfigurationMap(configKey, configValue);
			}
		} else {
			List<Map<String, String>> items = _configurationServiceClient.getItems(null, null);
			if (items == null) return;
			for (Map<String, String> item : items) {
				String component = item.get("component");
				String key = item.get("key");
				String value = item.get("value");
				_configurationKeyToValueMap.put(component+"."+key, value);
			}
		}
	}

	private class UpdateThread implements Runnable {
		@Override
		public void run() {
			try {
				refreshConfiguration();
			} catch (Exception e) {
				_log.error("Error updating configuration from TDM: "
						+ e.getMessage());
				e.printStackTrace();
			}
		}
	}

	@SuppressWarnings("unused")
	@PostConstruct
	private void startUpdateProcess() {
		if (_configurationServiceClient.isLocal()) {
			_log.info("using local oba configuration");
		} else {
			_log.info("using tdm configuration");
		}

		_taskScheduler
				.scheduleWithFixedDelay(new UpdateThread(), 5 * 60 * 1000); // 5m
	}

	@Override
	public String getConfigurationValueAsString(String configurationItemKey,
			String defaultValue) {
		String value = null;
		if (_configurationServiceClient.isLocal()) {
			_log.debug("using localConfiguration=" + _localConfiguration);
			try {
				value = getLocalConfigurationValue(configurationItemKey);
			} catch (Exception e) {
				_log.error("lookup up local config failed:", e);
			}
			_log.debug("for key=" + configurationItemKey + " found " + value);
			if (value == null) {
				return defaultValue;
			}
			return value;
		}

		value = _configurationKeyToValueMap.get(configurationItemKey);

		if (value == null) {
			return defaultValue;
		} else {
			return value;
		}
	}

	

	@Override
	public Float getConfigurationValueAsFloat(String configurationItemKey,
			Float defaultValue) {
		try {
			String defaultValueAsString = ((defaultValue != null) ? defaultValue
					.toString() : null);

			return Float.parseFloat(getConfigurationValueAsString(
					configurationItemKey, defaultValueAsString));
		} catch (NumberFormatException ex) {
			return defaultValue;
		}
	}

	@Override
	public Integer getConfigurationValueAsInteger(String configurationItemKey,
			Integer defaultValue) {
		try {
			String defaultValueAsString = ((defaultValue != null) ? defaultValue
					.toString() : null);

			return Integer.parseInt(getConfigurationValueAsString(
					configurationItemKey, defaultValueAsString));
		} catch (NumberFormatException ex) {
			return defaultValue;
		}
	}

	@Override
	public Boolean getConfigurationValueAsBoolean(String configurationItemKey, Boolean defaultValue) {
		try {
			String defaultValueAsString = ((defaultValue != null) ? defaultValue.toString() : null);
			String valueAsString = getConfigurationValueAsString(configurationItemKey, defaultValueAsString);
			if (valueAsString == null) return defaultValue;
			return Boolean.parseBoolean(valueAsString);
		} catch(Exception any) {
			return defaultValue;
		}
	}

	@Override
	public Double getConfigurationValueAsDouble(String configurationItemKey,
			Double defaultValue) {
		try {
			String defaultValueAsString = ((defaultValue != null) ? defaultValue
					.toString() : null);

			return Double.parseDouble(getConfigurationValueAsString(
					configurationItemKey, defaultValueAsString));
		} catch (NumberFormatException ex) {
			return defaultValue;
		}
	}

	@Override
	public void setConfigurationValue(String component,
			String configurationItemKey, String value) throws Exception {
		if (StringUtils.isBlank(value) || value.equals("null")) {
			throw new Exception(
					"Configuration values cannot be null (or 'null' as a string!).");
		}

		if (StringUtils.isBlank(configurationItemKey)) {
			throw new Exception("Configuration item key cannot be null.");
		}

		String currentValue = _configurationKeyToValueMap
				.get(configurationItemKey);

		if (StringUtils.isNotBlank(currentValue) && currentValue.equals(value)) {
			return;
		}

		if (_localConfiguration != null) {
			_log.error("setConfigurationValue not supported for _localConfiguration!");
			throw new UnsupportedOperationException();
		}

		_configurationServiceClient.setConfigItem("config", component,
				configurationItemKey, value);
		updateConfigurationMap(configurationItemKey, value);
	}

	@Override
	public Map<String, String> getConfiguration() {
		try {
			refreshConfiguration();
		} catch (Exception e) {
			_log.error("Error updating configuration from TDM: "
					+ e.getMessage());
			e.printStackTrace();
		}
		return _configurationKeyToValueMap;
	}

	@Override
	/**
	 * support for agency-based configuration.  Looks like this:
	 * {"component": "agency_1", "key": "hideScheduleInfo", "value": "true"}
	 */
	public boolean getConfigurationFlagForAgency(String agencyId, String configurationItemKey) {
		try {
			// for agency configuration the component is "agency_" + agency_id
			String item = _configurationServiceClient.getItem(AGENCY_COMPONENT + agencyId, configurationItemKey);
			return "true".equalsIgnoreCase(item);
		} catch (Exception any) {
			_log.error("exception for (" + agencyId + ", " + configurationItemKey + ")", any);
			return false;
		}
	}

	@Override
	public Set<String> getAgenciesWithFlag(String configurationItemKey) {
		Set<String> agencyIds = new HashSet<String>();
		try {
			List<Map<String, String>> items = _configurationServiceClient.getItems("config", "list");
			if (items == null) return agencyIds;
			// as in getItem, the first of several items with the same key counts
			Set<String> seen = new HashSet<String>();
			// the items are parsed JSON, so a value may not be a String whatever
			// its declared type; one such item must not affect the other agencies
			for (Map<?, ?> item : items) {
				Object component = item.get("component");
				Object value = item.get("value");
				if (component instanceof String && ((String) component).startsWith(AGENCY_COMPONENT)
						&& configurationItemKey.equals(item.get("key")) && seen.add((String) component)
						&& value instanceof String && "true".equalsIgnoreCase((String) value)) {
					agencyIds.add(((String) component).substring(AGENCY_COMPONENT.length()));
				}
			}
		} catch (Exception any) {
			_log.error("exception for (" + configurationItemKey + ")", any);
		}
		return agencyIds;
	}

	@Override
	public Map<String, List<ConfigParameter>> getParametersFromLocalFile() {
		return _configurationServiceClient.getParametersFromLocalFile();
	}

	// Local Config Methods
	
	private String getLocalConfigurationValue(String configurationItemKey)
			throws Exception {
		return _configurationServiceClient.getItem(null, configurationItemKey);
	}

}
