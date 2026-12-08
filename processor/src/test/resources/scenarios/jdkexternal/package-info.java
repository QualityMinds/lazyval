/**
 * Lists a JDK type as an external type. Compiled with {@code --release}, javac reads JDK classes from
 * {@code ct.sym}, which holds only their public API, so the processor sees no backing field.
 */
@LazyvalConfiguration(externalTypes = {Year.class, Year.class})
package scenarios.jdkexternal;

import com.qualityminds.lazyval.LazyvalConfiguration;

import java.time.Year;
