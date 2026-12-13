/*******************************************************************************
 * Copyright (c) 2009 Actuate Corporation.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 *
 * Contributors:
 *  Actuate Corporation  - initial API and implementation
 *******************************************************************************/

package org.eclipse.birt.core.internal.plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

import org.eclipse.birt.core.script.IScriptEngineFactory;
import org.eclipse.birt.core.script.ScriptEngineFactoryManager;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtension;
import org.eclipse.core.runtime.IExtensionPoint;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.Platform;

public class ScriptEngineFactoryManagerImpl extends ScriptEngineFactoryManager {

	HashMap<String, IConfigurationElement> configs;

	public ScriptEngineFactoryManagerImpl() {
		super();
	}

	private synchronized Map<String, IConfigurationElement> getConfigs() {
		if (configs == null) {
			configs = new HashMap<>();
			IExtensionRegistry extensionRegistry = Platform.getExtensionRegistry();
			IExtensionPoint extensionPoint = extensionRegistry
					.getExtensionPoint("org.eclipse.birt.core.ScriptEngineFactory");

			IExtension[] extensions = extensionPoint.getExtensions();
			for (IExtension extension : extensions) {
				IConfigurationElement[] configurations = extension.getConfigurationElements();
				for (IConfigurationElement configuration : configurations) {
					String scriptName = configuration.getAttribute("scriptName");
					configs.put(scriptName, configuration);
				}
			}

		}
		return configs;
	}

	@Override
	protected IScriptEngineFactory createFactory(String language) {
		if (getConfigs().containsKey(language)) {
			IConfigurationElement configuration = configs.get(language);
			try {
				Object object = configuration.createExecutableExtension("factoryClass");
				if (object instanceof IScriptEngineFactory) {
					return (IScriptEngineFactory) object;
				}
			} catch (CoreException e) {
				logger.log(Level.SEVERE, e.getLocalizedMessage(), e);
			}
		}
		return null;
	}
}
