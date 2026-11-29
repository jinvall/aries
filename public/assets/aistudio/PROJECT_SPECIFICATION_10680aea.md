# PROJECT SPECIFICATION
# Spatial RF Reconnaissance, Floor-Plan Mapping & Wireless Device Intelligence
## Complete Android Application Implementation Specification

---

# 1. PROJECT PURPOSE

Build a native Android application that combines:

- Camera-assisted floor-plan generation.
- Indoor spatial mapping.
- Device sensor integration.
- Wi-Fi discovery.
- Bluetooth and BLE discovery.
- RF signal-strength surveying.
- Wireless device identification.
- MAC address analysis.
- Randomized MAC correlation.
- Spatial transmitter-location estimation.
- Device fingerprinting.
- User-assisted identification.
- Historical signal analysis.
- Interactive 2D and 2.5D visualization.
- Persistent project storage.
- Detailed device inspection.
- Evidence-based reporting.

The application should function as a portable RF awareness, wireless reconnaissance, and environmental mapping instrument.

Its primary objective is to construct a spatial representation of an environment, discover observable wireless transmitters, collect their available identifying information, and estimate their physical locations through measurements gathered at multiple positions.

The application must operate using a single Android handset for its core functionality.

External hardware integrations may be added as optional extensions.

The application must distinguish between:

1. Directly observed technical information.
2. Algorithmically inferred information.
3. User-entered information.
4. User-confirmed information.

Never represent an inference as a verified fact.

---

# 2. REPOSITORY AUDIT AND DEVELOPMENT GOVERNANCE

Before implementing anything:

1. Inspect the complete repository.
2. Identify the existing Android application architecture.
3. Inspect the Gradle wrapper, AGP, Kotlin, Java, compile SDK, target SDK, and minimum SDK.
4. Identify existing navigation, UI architecture, database, dependency injection, and testing frameworks.
5. Identify existing camera, sensor, networking, and Bluetooth integrations.
6. Identify reusable components.
7. Identify hardware and Android API limitations.
8. Document architectural risks and dependencies.

Preserve the existing application architecture wherever practical.

Do not arbitrarily upgrade Gradle, AGP, Kotlin, or other dependencies.

Use Kotlin and Jetpack Compose if compatible with the existing project.

Implement functionality in independent modules with defined interfaces.

Do not create decorative or nonfunctional UI.

Do not create fake scan results or synthetic RF observations and present them as actual measurements.

Do not introduce placeholder implementations to make an incomplete feature appear functional.

All controls must connect to actual functionality.

All modifications must be tested.

Where tests do not exist, establish the required infrastructure and write them.

Maintain a project implementation log and a feature completion registry.

A feature is not complete until its implementation, persistence, error handling, and tests have been verified.

---

# 3. CORE APPLICATION ARCHITECTURE

Organize the application into the following independent functional systems.

## 3.1 Environment Mapping Engine

Responsible for:

- Camera-based environment scanning.
- Room geometry.
- Floor-plan generation.
- Sensor positioning.
- Spatial coordinate systems.
- Floor elevations.
- Height calibration.
- Room and structural object management.

## 3.2 RF Discovery Engine

Responsible for:

- Wi-Fi scanning.
- Bluetooth scanning.
- BLE advertisements.
- Available metadata extraction.
- MAC address analysis.
- ASCII extraction.
- Device observation records.
- Scan scheduling and history.

## 3.3 Device Intelligence Engine

Responsible for:

- Device identification.
- Manufacturer identification.
- Address correlation.
- Device fingerprinting.
- Randomized MAC analysis.
- Candidate device grouping.
- Classification.
- Confidence and evidence management.

## 3.4 Spatial Survey Engine

Responsible for:

- Associating observations with physical positions.
- RSSI measurement history.
- Directional sampling.
- Signal fingerprinting.
- Distance estimation.
- Transmitter location estimation.
- Confidence and uncertainty calculations.

## 3.5 Visualization Engine

Responsible for:

- Interactive floor plans.
- Device plotting.
- 2D and 2.5D visualization.
- Signal heatmaps.
- Measurement points.
- Annotations.
- Editing and layer management.

## 3.6 Persistence and Reporting Engine

Responsible for:

- Environment storage.
- Device records.
- Observation histories.
- User annotations.
- Spatial records.
- Project backup.
- Export and reporting.
- Database migrations.

These systems must communicate through explicit interfaces rather than tightly coupled UI implementations.

---

# 4. ENVIRONMENT AND FLOOR-PLAN CONSTRUCTION

Implement multiple persistent environment profiles.

Each environment represents a physical location that can contain multiple floors and rooms.

## 4.1 Camera-Assisted Mapping

Use ARCore where supported.

Integrate:

- Camera image tracking.
- Visual-inertial positioning.
- Plane detection.
- Depth API where available.
- Surface estimation.
- Spatial anchors where appropriate.
- Camera orientation.
- Movement tracking.

Allow the user to walk through an environment while constructing a spatial representation.

Detect and represent:

- Walls.
- Floors.
- Ceilings.
- Doors.
- Windows.
- Room boundaries.
- Hallways.
- Openings.
- Structural obstacles.

Provide manual geometry correction.

Do not assume that camera-based reconstruction is perfectly accurate.

Track positioning uncertainty and drift.

## 4.2 Manual Floor-Plan Editor

Provide a complete manual editor for devices without compatible AR functionality and for correcting generated geometry.

Support:

- Drawing walls.
- Setting wall lengths.
- Setting wall thickness.
- Creating rooms.
- Room naming.
- Door placement.
- Window placement.
- Hallways.
- Room dimensions.
- Floor dimensions.
- Ceiling heights.
- Floor elevations.
- Structural annotations.
- Scale calibration.

Support importing an existing floor-plan image as a background reference, with user-controlled scaling and alignment.

## 4.3 Sensor Integration

Use available Android hardware:

- Accelerometer.
- Gyroscope.
- Magnetometer.
- Compass.
- Barometer.
- Camera.
- Depth sensor, if available.
- GNSS, when useful for outdoor positioning.

Record hardware availability and accuracy.

Provide calibration procedures.

Do not assume that a handset contains a barometer, depth sensor, or other optional hardware.

## 4.4 Phone Height and Survey Configuration

Allow configuration of:

- Phone height above floor.
- Phone orientation.
- Handheld or mounted operation.
- Floor elevation.
- Survey elevation.
- Measurement position.
- Sensor calibration.
- Compass correction.

Allow phone height to be changed during a survey.

Store the height associated with each observation.

---

# 5. 2D AND 2.5D SPATIAL MODEL

Implement a consistent coordinate system.

Use:

- X: horizontal position.
- Y: horizontal position.
- Z: vertical elevation.

Support multiple floors and independent floor elevations.

## 5.1 2D Mode

Display:

- Room geometry.
- Walls.
- Doors.
- Windows.
- Device markers.
- Survey points.
- Signal heatmaps.
- Annotations.
- Device uncertainty regions.

## 5.2 2.5D Mode

Allow vertical visualization of:

- Floor elevation.
- Ceiling height.
- Phone observation height.
- Estimated transmitter height.
- Vertical signal observations.
- Device floor assignment.

Phone height must not automatically be interpreted as transmitter height.

Only estimate transmitter elevation when sufficient independent evidence exists.

Otherwise, display the vertical location as unknown or uncertain.

Allow switching between 2D and 2.5D without losing information.

---

# 6. WI-FI DISCOVERY ENGINE

Use supported Android Wi-Fi scanning APIs.

Collect every available field exposed by the operating system.

Include:

- SSID.
- BSSID.
- RSSI.
- Frequency.
- Channel.
- Capabilities.
- Security information.
- Timestamp.
- Scan freshness.
- Available information elements.
- Available vendor-specific information.
- Available additional metadata.

Support:

- 2.4 GHz.
- 5 GHz.
- 6 GHz where supported.
- Available additional bands exposed by the hardware and OS.

Identify:

- Access points.
- Routers.
- Repeaters.
- Mesh nodes.
- Unknown Wi-Fi transmitters.
- Potential wireless clients where observable information permits.

Do not claim to discover every wireless client on a network from ordinary Wi-Fi scanning.

Track:

- Scan start.
- Scan completion.
- Scan failure.
- Scan throttling.
- Cached results.
- Permission restrictions.
- Unsupported bands.
- Hardware limitations.

Never silently substitute stale observations for fresh measurements.

---

# 7. BLUETOOTH AND BLE DISCOVERY ENGINE

Implement Bluetooth Classic discovery where supported and BLE advertisement scanning.

Capture available:

- Device address.
- Device name.
- RSSI.
- Advertisement timestamp.
- Manufacturer-specific data.
- Service UUIDs.
- Service data.
- Advertising flags.
- Raw advertisement bytes.
- Transmission power, if exposed.
- Available metadata.

Support BLE service identification.

Preserve the original advertisement data.

Allow decoded representations and hexadecimal views.

Support repeated observations and advertisement history.

Do not assume that all Bluetooth devices advertise their identity or remain discoverable continuously.

---

# 8. MAC ADDRESS ANALYSIS ENGINE

This is a major feature and must be implemented independently of basic device discovery.

The application must understand the distinction between universally administered and locally administered MAC addresses.

## 8.1 MAC Address Parsing

Parse 48-bit MAC addresses into six octets.

Expose:

- First octet.
- Second octet.
- Third octet.
- Fourth octet.
- Fifth octet.
- Sixth octet.

Extract:

- I/G bit.
- U/L bit.
- Universal/local classification.
- Individual/group classification.
- OUI.
- Remaining interface identifier.

Implement bit-level validation.

For the U/L bit, inspect bit 1 of the first octet.

A locally administered address must not automatically be classified as randomized.

Locally administered addresses can be generated for multiple reasons.

## 8.2 OUI and Manufacturer Lookup

Implement an offline-capable OUI lookup database.

Support database updates.

Where an address is universally administered, attempt manufacturer identification using the appropriate registered prefix.

Do not assume that a locally administered address identifies the original hardware manufacturer.

Expose lookup provenance and confidence.

## 8.3 Randomized MAC Analysis

Recognize that randomized addresses may be:

- Persistent per network.
- Persistent per device.
- Rotated periodically.
- Generated per connection or session.
- Changed following operating-system or privacy-policy events.

Do not assume that particular trailing octets remain constant.

Do not assume that the fourth/fifth or fifth/sixth octets are reliable identity indicators.

Implement configurable comparison heuristics:

- Full address equality.
- OUI equality.
- Prefix similarity.
- Suffix similarity.
- Bitwise similarity.
- Locally administered bit.
- Address change frequency.
- Observation time correlation.

Treat prefix and suffix similarity as weak evidence.

Never infer a physical device identity from a shared MAC prefix or suffix alone.

## 8.4 MAC Observation History

Every observed address must be preserved independently.

Store:

- Full address.
- Address type.
- U/L classification.
- I/G classification.
- OUI result.
- First observed.
- Last observed.
- Observation count.
- Associated radio technology.
- Associated device candidate.
- Historical signal measurements.

When a transmitter changes its address, preserve the previous address record.

Do not overwrite or discard earlier addresses.

---

# 9. DEVICE IDENTITY AND CORRELATION ENGINE

A MAC address is not necessarily a physical device identity.

Implement a separate logical identity system.

Use three distinct database concepts:

### A. Physical Device Candidate

Represents a potential physical transmitter or device.

### B. Address Identity

Represents an individual observed Wi-Fi or Bluetooth address.

### C. Observation

Represents an actual measurement or discovery event.

One physical device candidate may be associated with multiple address identities.

One address identity may have many observations.

Multiple address identities must not automatically be merged.

## 9.1 Correlation Evidence

Compare available characteristics:

- Full MAC address.
- MAC address history.
- OUI.
- Prefix.
- Suffix.
- Address rotation pattern.
- Wi-Fi SSID association.
- BSSID association.
- BLE service UUIDs.
- BLE manufacturer data.
- Device names.
- Advertisement fingerprints.
- Available vendor metadata.
- RSSI movement patterns.
- Observation timing.
- Spatial proximity.
- Signal behavior.
- User-provided identification.

Give each correlation method an evidence strength.

## 9.2 Correlation Confidence

Implement confidence categories:

- Unrelated.
- Insufficient evidence.
- Possible correlation.
- Probable correlation.
- Strong correlation.
- User-confirmed relationship.

The correlation engine must explain which evidence contributed to its conclusion.

Do not represent an algorithmic confidence score as a statistically calibrated probability unless it has been validated against appropriate ground-truth data.

## 9.3 Candidate Management

Allow users to:

- Merge candidate identities.
- Separate incorrectly merged candidates.
- Link addresses.
- Unlink addresses.
- Confirm a physical device.
- Reject a correlation.
- Mark a device unknown.
- Add a manual identity.
- Review the complete correlation history.

All identity modifications must be auditable.

Preserve the original address and observation records even when candidates are merged or separated.

Never destroy historical data during a merge.

---

# 10. ASCII AND RAW DATA EXTRACTION

Implement a dedicated data extraction engine.

Inspect every accessible source field for printable ASCII strings.

Sources include:

- SSIDs.
- BLE local names.
- Manufacturer-specific data.
- Service data.
- Available information elements.
- Available vendor-specific information.
- Raw advertisement bytes.
- Other accessible metadata.

Provide:

- Printable ASCII extraction.
- UTF-8 decoding where appropriate.
- Hexadecimal representation.
- Raw byte preservation.
- Extraction offsets.
- Source-field identification.
- Decoding status.
- Character validation.

Preserve the original bytes.

Do not interpret arbitrary binary data as reliable text without identifying the decoding method.

Allow searching extracted strings across all discovered devices.

---

# 11. SPATIAL RF SURVEY ENGINE

Associate every observation with the physical position and orientation of the handset at the time of measurement.

Store:

- X.
- Y.
- Z.
- Floor.
- Phone height.
- Heading.
- Orientation.
- Position accuracy.
- RSSI.
- Frequency.
- Channel.
- Scan technology.
- Device address.
- Device candidate.
- Timestamp.
- Scan freshness.
- Observation quality.

## 11.1 Survey Operation

Allow the user to:

- Walk through an environment.
- Pause at selected measurement points.
- Automatically collect available observations.
- Manually mark sampling positions.
- Repeat observations.
- Rescan selected devices.
- Perform stationary 360-degree surveys.
- Perform directional surveys.
- Compare multiple survey sessions.

Associate each measurement with its position and heading.

## 11.2 RSSI Analysis

Implement:

- Minimum RSSI.
- Maximum RSSI.
- Average RSSI.
- Median RSSI.
- Signal variance.
- Signal standard deviation.
- Signal history.
- Temporal changes.
- Signal consistency.
- Observation density.

Support configurable measurement windows and filtering.

Do not treat a single RSSI value as an accurate distance measurement.

## 11.3 Location Estimation

Implement several independent algorithms.

1. Calibrated log-distance path-loss model.
2. Multi-position RSSI estimation.
3. Weighted least-squares estimation.
4. Signal fingerprinting.
5. Directional RSSI analysis.
6. Temporal signal analysis.
7. Multi-floor spatial comparison.

Allow calibration of the environmental path-loss exponent and reference signal strength.

Account for:

- Walls.
- Floors.
- Building materials.
- Obstructions.
- Multipath propagation.
- Antenna orientation.
- Phone orientation.
- Frequency differences.
- Measurement variability.

Use uncertainty regions when precise location is not supported by the collected evidence.

## 11.4 Directional Survey

Implement a stationary directional scanning workflow.

The user stands at a known position and rotates the handset.

Record:

- Heading.
- RSSI.
- Frequency.
- Device address.
- Timestamp.
- Position.
- Heading accuracy.

Generate a polar signal-strength plot.

Repeat from multiple positions.

Combine directional measurements to narrow possible transmitter locations.

Do not call this true antenna-based direction finding.

It is directional signal sampling using a handset with an antenna whose response characteristics may vary by orientation.

---

# 12. RF HEATMAP AND ANOMALY DETECTION

Implement separate and combined RF heatmaps.

Allow heatmaps for:

- Individual Wi-Fi devices.
- Individual BLE devices.
- Selected device groups.
- All detected transmitters.
- Historical survey sessions.
- Signal strength.
- Observation density.
- Signal variability.
- Uncertainty.

Implement anomaly detection for:

- Newly observed transmitters.
- Previously observed transmitters disappearing.
- Intermittent devices.
- Unusually persistent advertisements.
- Sudden signal changes.
- New MAC addresses.
- Possible address rotation.
- Unusual device appearance patterns.
- Changes in previously established RF fingerprints.

Anomaly detection must distinguish between a measured change and a suspected explanation.

Do not automatically classify an unknown transmitter as a hidden surveillance device.

---

# 13. USER-ASSISTED DEVICE IDENTIFICATION

Implement a structured question-and-answer system.

Questions should be contextual and optional.

Examples:

- Is this a known device?
- Is it stationary?
- Is it believed to be inside this environment?
- Is it associated with a known room?
- Does it belong to the user's network?
- Has it been physically identified?
- Does its signal increase in a particular direction?
- Does it disappear when leaving a room?
- Does it appear at multiple floors?
- Does it correspond to a known appliance or installation?

Store answers as user-supplied evidence.

Allow answers to be revised.

Keep technical observations and user assertions separate.

Use answers to refine candidate classification and location estimates, but do not automatically promote user assertions to verified technical facts.

---

# 14. DEVICE INSPECTOR

Selecting any plotted device must open a comprehensive inspection panel.

## 14.1 Identity

Display:

- Device candidate ID.
- Device name.
- Device category.
- MAC address or available address.
- Address type.
- Manufacturer.
- OUI information.
- SSID.
- BLE identifiers.
- Model information, if available.
- Identity confidence.
- Correlation evidence.

## 14.2 RF Information

Display:

- Current RSSI.
- Average RSSI.
- Minimum RSSI.
- Maximum RSSI.
- Signal variance.
- Frequency.
- Channel.
- First observed.
- Last observed.
- Observation count.
- Signal history.
- Survey positions.
- Directional readings.

## 14.3 Raw Data

Expose all collected data available to the application.

Provide expandable sections for:

- Original scan records.
- Wi-Fi information elements.
- BLE advertisement payloads.
- Manufacturer data.
- Service data.
- Hexadecimal representation.
- ASCII extraction.
- Decoded metadata.
- Historical address records.

Do not claim unrestricted packet capture.

Standard Android Wi-Fi scanning APIs do not provide arbitrary raw 802.11 packet capture.

Clearly identify the source and accessibility of every data field.

## 14.4 Device History

Provide:

- Address changes.
- Identity correlations.
- Location estimates over time.
- RSSI changes.
- First and last observations.
- User annotations.
- Manual modifications.
- Survey session history.

---

# 15. INTERACTIVE FLOOR-PLAN DEVICE MANAGEMENT

Every plotted device marker must support:

- Select.
- Highlight.
- Drag and reposition.
- Manual coordinate editing.
- Rename.
- Annotate.
- Classify.
- Hide.
- Show.
- Delete.
- Restore where supported.
- Lock position.
- Assign to room.
- Assign to floor.
- Mark confirmed.
- Mark unconfirmed.
- Mark unknown.

Support undo and redo.

Allow multiple device selections.

Allow device groups.

Provide independent layer controls.

## Critical Separation

Maintain separate fields for:

1. Algorithmically estimated position.
2. User-adjusted position.
3. User-confirmed position.
4. Original observation positions.

Dragging a marker must never modify original measurements.

The application must retain the original estimated position so the user can restore it.

Deleting a plotted marker must not silently destroy historical measurement data.

Provide an explicit distinction between removing a visualization and permanently deleting underlying records.

Hiding a marker must not remove its observations.

---

# 16. DEVICE CATEGORIES

Provide configurable classifications:

- Wi-Fi access point.
- Router.
- Mesh node.
- Wireless client.
- Bluetooth device.
- BLE beacon.
- Smart home equipment.
- Camera.
- Sensor.
- Computer.
- Mobile device.
- Audio equipment.
- Network equipment.
- Unknown transmitter.
- Unclassified.

Allow user-created categories.

Device categories must be evidence-based.

Do not identify a physical device type using manufacturer information alone.

---

# 17. ADDITIONAL RECONNAISSANCE MODULES

Design a modular architecture for additional sensor-based discovery.

These modules are optional and must clearly expose hardware requirements.

## 17.1 Magnetometer Survey

Record magnetic field strength and orientation.

Provide:

- Background baseline.
- Localized anomalies.
- Spatial magnetic heatmap.
- Historical comparison.
- User annotations.

Do not classify magnetic anomalies as definitive electronic-device detections.

## 17.2 Optical Inspection

Use the camera to support:

- Visible camera inspection.
- Lens-like reflection identification.
- LED detection.
- Optical anomaly annotations.

Do not claim that image processing can reliably detect all concealed cameras.

## 17.3 Infrared Inspection

Where handset camera hardware supports useful infrared sensitivity, allow optional inspection.

Identify hardware limitations.

## 17.4 Acoustic Analysis

Where permitted, implement optional microphone-based environmental analysis.

Provide frequency visualization and configurable analysis windows.

Do not record conversations or collect speech content as part of ordinary RF surveys.

## 17.5 Thermal Inspection

Support optional external thermal camera integration.

Do not pretend that a conventional Android camera provides thermal imaging.

## 17.6 Wi-Fi RTT

Implement Wi-Fi RTT ranging where compatible hardware and access points are available.

Expose ranging availability and measurement accuracy.

Do not assume all discovered Wi-Fi devices support RTT.

## 17.7 External SDR Integration

Design a future adapter interface for software-defined radio hardware.

Allow future support for:

- Spectrum analysis.
- Waterfall visualization.
- Frequency occupancy.
- Signal recording.
- External RF measurements.

An SDR must remain optional.

Do not attempt to implement general-purpose RF reception through unsupported handset APIs.

---

# 18. PERSISTENCE AND DATABASE DESIGN

Use Room with SQLite unless the existing project has an appropriate established alternative.

Persistence is mandatory.

Implement entities for:

- Environment.
- Floor.
- Room.
- Wall.
- Door.
- Window.
- Survey session.
- Survey position.
- Device candidate.
- Address identity.
- Device observation.
- RF measurement.
- Raw metadata.
- Extracted string.
- Device correlation.
- Correlation evidence.
- Device classification.
- User annotation.
- Spatial estimate.
- Heatmap configuration.
- Calibration settings.
- Report.
- Audit history.

Establish explicit relationships and indexes.

Preserve original measurement records.

Use transactions for related operations.

Implement database migrations.

Support:

- Multiple environments.
- Multiple floors.
- Multiple survey sessions.
- Historical observations.
- Persistent device identities.
- User modifications.
- Backup and restoration.

The application must preserve data across application restart, phone restart, interrupted scans, and project switching.

Do not rely on in-memory state for persistent functionality.

---

# 19. REPORTING AND EXPORT

Implement PDF, CSV, and JSON export.

Support:

1. Complete environment report.
2. Individual floor report.
3. Device inventory.
4. Individual device report.
5. Survey session report.
6. Selected device report.
7. RF anomaly report.
8. Device correlation report.

Include:

- Floor-plan images.
- Room geometry.
- Device inventory.
- Available MAC addresses.
- Manufacturer data.
- Device categories.
- Correlation evidence.
- Signal histories.
- RSSI measurements.
- Spatial observations.
- Estimated transmitter locations.
- Confidence and uncertainty.
- Extracted ASCII strings.
- Available raw metadata.
- User annotations.
- Survey timestamps.
- Calibration information.
- Technical limitations.

Distinguish:

- Direct measurements.
- Decoded metadata.
- Algorithmic inferences.
- User-entered information.
- User-confirmed information.

Allow complete project export and restoration.

---

# 20. USER INTERFACE AND NAVIGATION

The application must be organized around a primary spatial workspace.

Primary navigation:

1. Projects.
2. Floor Plan.
3. RF Scanner.
4. Survey.
5. Devices.
6. Heatmap.
7. Anomalies.
8. Reports.
9. Settings.

## Primary Workspace

Display:

- Interactive floor plan.
- Device markers.
- Survey position.
- Current scan state.
- Selected device information.
- Signal overlays.
- Room labels.
- Layer controls.
- Device filters.
- Search.
- Floor selection.

## Independent Map Layers

Provide independent visibility controls for:

- Structural geometry.
- Wi-Fi devices.
- Bluetooth devices.
- Unknown transmitters.
- Correlated device candidates.
- Survey positions.
- Signal heatmaps.
- Uncertainty regions.
- Annotations.
- Magnetic anomalies.
- Optical inspection findings.

## Device Inventory

Provide a sortable and searchable device list.

Allow sorting by:

- First observed.
- Last observed.
- RSSI.
- Device type.
- Manufacturer.
- Address.
- Confidence.
- Observation count.
- Room.
- Floor.

Selecting an inventory entry must highlight its corresponding plotted representation when one exists.

---

# 21. ANDROID PERMISSIONS AND BACKGROUND OPERATION

Implement appropriate Android permissions for the selected SDK and Android versions.

Account for:

- Wi-Fi scanning permissions.
- Location permissions where required.
- Nearby Wi-Fi devices permissions where applicable.
- Bluetooth scan permissions.
- Bluetooth connect permissions where applicable.
- Camera permission.
- Microphone permission for optional acoustic analysis.
- Foreground service requirements.
- Notification requirements.
- Storage and export restrictions.

Do not request permissions unrelated to enabled functionality.

Explain why each permission is required.

Implement user-controlled scanning sessions.

Support:

- Start.
- Pause.
- Resume.
- Stop.
- Session recovery.
- Battery-aware scanning.
- Scan throttling detection.
- Permission diagnostics.
- Hardware capability diagnostics.

Do not silently claim that background scanning continues when Android has suspended or restricted it.

---

# 22. TESTING REQUIREMENTS

Testing is mandatory.

Create unit tests, integration tests, and Android instrumentation tests.

## Floor-Plan Tests

- Coordinate transformations.
- Geometry persistence.
- Room construction.
- Wall placement.
- Floor elevation.
- 2.5D positioning.
- Scale calibration.
- Undo and redo.

## RF Tests

- Wi-Fi scan parsing.
- BLE advertisement parsing.
- RSSI calculations.
- Historical measurement retention.
- Scan freshness.
- Cached-result detection.
- ASCII extraction.
- Hex decoding.

## MAC Analysis Tests

- U/L bit parsing.
- I/G bit parsing.
- OUI lookup.
- Locally administered address classification.
- Universal address classification.
- Randomized address handling.
- Prefix and suffix comparison.
- Address history.
- Correlation evidence.

Test cases must include addresses with different U/L and I/G bit combinations.

Do not hardcode an assumption that particular trailing octets remain constant.

## Device Correlation Tests

- Exact address matches.
- Multiple addresses for one candidate.
- Similar but unrelated addresses.
- Conflicting evidence.
- User-confirmed merges.
- User-separated candidates.
- Merge and separation audit history.

## Spatial Tests

- Path-loss calculations.
- Calibration.
- Position estimation.
- Fingerprinting.
- Directional sampling.
- Confidence calculations.
- Uncertainty regions.
- Multi-floor positioning.

## Persistence Tests

- Database migrations.
- Interrupted writes.
- Application restart.
- Project restoration.
- Observation retention.
- Annotation retention.
- Device editing.
- Marker deletion and hiding.

## Visualization Tests

- Marker selection.
- Dragging.
- Layer visibility.
- Device filtering.
- Floor switching.
- Undo and redo.
- Restoration of estimated coordinates.

Do not claim real-world positioning accuracy from unit tests alone.

Actual RF accuracy requires testing on physical Android hardware in representative environments.

---

# 23. IMPLEMENTATION PHASES

Implement in controlled, verifiable phases.

## PHASE 0: REPOSITORY AUDIT

Inspect the repository and document:

- Existing architecture.
- Dependencies.
- SDK compatibility.
- Existing components.
- Hardware support.
- Testing infrastructure.
- Implementation risks.

Do not begin arbitrary modifications before completing the audit.

## PHASE 1: FOUNDATION

Implement:

- Navigation.
- Project management.
- Database.
- Environment profiles.
- Persistent settings.
- Audit infrastructure.

## PHASE 2: FLOOR-PLAN ENGINE

Implement:

- Camera-assisted mapping.
- Sensor integration.
- Manual geometry editor.
- Coordinate systems.
- Floor elevations.
- Phone-height configuration.
- Calibration.

## PHASE 3: RF DISCOVERY

Implement:

- Wi-Fi scanning.
- BLE scanning.
- Metadata extraction.
- ASCII extraction.
- MAC analysis.
- OUI lookup.
- Persistent observations.

## PHASE 4: DEVICE INTELLIGENCE

Implement:

- Device candidates.
- Address identities.
- MAC randomization analysis.
- Address histories.
- Device fingerprinting.
- Correlation engine.
- Evidence scoring.
- User-assisted identification.

## PHASE 5: SPATIAL SURVEY

Implement:

- Position-associated measurements.
- RSSI history.
- Directional surveys.
- Signal fingerprinting.
- Path-loss calibration.
- Location estimation.
- Confidence and uncertainty.

## PHASE 6: INTERACTIVE VISUALIZATION

Implement:

- 2D mapping.
- 2.5D mapping.
- Device plotting.
- Dragging and editing.
- Annotations.
- Heatmaps.
- Layer visibility.
- Historical views.

## PHASE 7: DEVICE INSPECTOR AND REPORTING

Implement:

- Complete device inspector.
- Raw metadata.
- ASCII inspection.
- Correlation history.
- PDF reports.
- CSV exports.
- JSON project export/import.

## PHASE 8: ADDITIONAL RECONNAISSANCE

Implement available optional modules:

- Magnetometer.
- Optical inspection.
- Acoustic analysis.
- Wi-Fi RTT.
- External thermal camera integration.
- SDR adapter architecture.

## PHASE 9: FINAL VERIFICATION

Run:

- Full build.
- Unit tests.
- Integration tests.
- Instrumentation tests.
- Database migration tests.
- Permission tests.
- Hardware capability checks.
- Persistence and recovery tests.
- Real-device RF survey tests.

Produce a final implementation report.

---

# 24. NON-NEGOTIABLE ENGINEERING RULES

1. No fabricated RF observations.
2. No fake device identities.
3. No automatic assumption that a locally administered MAC is randomized.
4. No assumption that trailing MAC octets remain constant.
5. No assumption that a MAC address permanently identifies a physical device.
6. No destructive replacement of historical address records.
7. No unsubstantiated device correlation.
8. No exact location claims from RSSI alone.
9. No unsupported packet-capture claims.
10. No silent use of stale scan data.
11. No discarded survey observations.
12. No loss of annotations or user modifications.
13. No nonfunctional buttons.
14. No unimplemented placeholder screens.
15. No feature marked complete without testing.
16. No reliance on external hardware for core functionality.
17. No hidden transformation of user-confirmed data into algorithmic estimates.
18. No automatic deletion of underlying observations when a plotted marker is removed.
19. No unreported hardware or Android API limitations.
20. No unnecessary architectural rewrites.

# 25. FINAL ACCEPTANCE CRITERIA

The application is considered functionally complete when the user can:

1. Create a new environment.
2. Scan and construct a floor plan using the camera and available sensors.
3. Correct the floor plan manually.
4. Configure phone height and floor elevation.
5. Start a Wi-Fi and Bluetooth discovery session.
6. Discover and record available wireless transmitters.
7. Inspect available MAC addresses and determine their local/universal classification.
8. Examine manufacturer information where available.
9. Extract printable ASCII strings from accessible metadata.
10. Preserve raw advertisement and scan metadata.
11. Detect address changes without destroying previous records.
12. Correlate potential randomized MAC identities using multiple independent evidence sources.
13. Collect measurements at multiple physical positions.
14. Perform directional RSSI surveys.
15. Estimate transmitter locations with uncertainty.
16. Plot discovered device candidates on the floor plan.
17. Highlight and inspect every plotted device.
18. Drag, move, edit, annotate, hide, and delete plotted representations.
19. Preserve historical observations independently of marker modifications.
20. Generate RF heatmaps.
21. View 2D and 2.5D spatial representations.
22. Save and reopen complete environments.
23. Generate device, survey, and environment reports.
24. Export and restore complete projects.

The finished application must be a cohesive, persistent spatial RF reconnaissance and device intelligence system.

It must not be reduced to a conventional Wi-Fi scanner, a static floor-plan editor, or a collection of disconnected sensor demonstrations.

Begin with Phase 0.

Document findings, architectural decisions, technical limitations, and the implementation sequence before proceeding.
