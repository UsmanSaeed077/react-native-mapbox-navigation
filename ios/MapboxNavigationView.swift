
import CoreLocation
import MapboxCoreNavigation
import MapboxNavigation
import MapboxDirections
@_spi(Restricted) import MapboxMaps
import UIKit

extension UIView {
    var parentViewController: UIViewController? {
        var parentResponder: UIResponder? = self
        while parentResponder != nil {
            parentResponder = parentResponder!.next
            if let viewController = parentResponder as? UIViewController {
                return viewController
            }
        }
        return nil
    }
}

public protocol MapboxCarPlayDelegate {
    func connect(with navigationView: MapboxNavigationView)
    func disconnect()
}

public protocol MapboxCarPlayNavigationDelegate {
    func startNavigation(with navigationView: MapboxNavigationView)
    func endNavigation()
}

public class MapboxNavigationView: UIView, NavigationViewControllerDelegate, ParticipantsManagerDelegate, CLLocationManagerDelegate, AnnotationInteractionDelegate {
  public weak var navViewController: NavigationViewController?
  public var indexedRouteResponse: IndexedRouteResponse?

  var embedded: Bool
  var embedding: Bool

  @objc public var startOrigin: NSArray = [] {
    didSet { setNeedsLayout() }
  }

  var waypoints: [Waypoint] = [] {
    didSet { setNeedsLayout() }
  }

  func setWaypoints(waypoints: [MapboxWaypoint]) {
    self.waypoints = waypoints.enumerated().map { (index, waypointData) in
      let name = waypointData.name as? String ?? "\(index)"
      let waypoint = Waypoint(coordinate: waypointData.coordinate, name: name)
      waypoint.separatesLegs = waypointData.separatesLegs
      return waypoint
    }
  }

  @objc var destination: NSArray = [] {
    didSet { setNeedsLayout() }
  }

  @objc var shouldSimulateRoute: Bool = false
  @objc var showsEndOfRouteFeedback: Bool = false {
    didSet { applyNavigationChrome() }
  }
  @objc var showContinuousAlternatives: Bool = true {
    didSet { applyNavigationChrome() }
  }
  @objc var showReportButton: Bool = false {
    didSet { applyNavigationChrome() }
  }
  @objc var showsReportFeedback: Bool = false {
    didSet { applyNavigationChrome() }
  }
  @objc var showBottomBanner: Bool = true {
    didSet { applyNavigationChrome() }
  }
  @objc var showMapboxLogo: Bool = true {
    didSet { applyNavigationChrome() }
  }
  @objc var showAttributionButton: Bool = true {
    didSet { applyNavigationChrome() }
  }
  private weak var reportButton: UIButton?
  private weak var overviewButton: UIButton?
  private var resumeButtonBottomConstraint: NSLayoutConstraint?
  private var navigationStopped = false
  @objc var showCancelButton: Bool = false
  @objc var hideStatusView: Bool = false {
    didSet { updateStatusViewVisibility() }
  }
  @objc var mute: Bool = false
  @objc var distanceUnit: NSString = "imperial"
  @objc var language: NSString = "us"
  @objc var destinationTitle: NSString = "Destination"
  @objc var travelMode: NSString = "driving-traffic"
  @objc var customizedRoute: Bool = false {
    didSet { setNeedsLayout() }
  }
  @objc var directionsResponse: NSString = "" {
    didSet { setNeedsLayout() }
  }
  @objc var showUserName: Bool = false {
    didSet {
      if oldValue != showUserName {
        usernameSideById = [:]
        updateParticipantsOnMap(latestParticipants)
      }
    }
  }

  private let connectorLocationManager = CLLocationManager()
  private var waitingForConnectorLocation = false
  private var savedDriveResponse: IndexedRouteResponse?
  private var savedDriveOptions: NavigationRouteOptions?
  private var guidingOnConnector = false
  private var switchingToSavedDrive = false
  private let originArrivalRadius: CLLocationDistance = 50
  private let savedDriveSourceId = "saved-drive-source"
  private let savedDriveLayerId = "saved-drive-layer"
  private let savedDriveCasingLayerId = "saved-drive-casing-layer"
  private let driveLineColor = UIColor(red: 0.118, green: 0.533, blue: 0.898, alpha: 1)
  private let connectorColor = UIColor(red: 0.961, green: 0.486, blue: 0.0, alpha: 1)
  private var driveTrafficColors: (unknown: UIColor, low: UIColor, moderate: UIColor, heavy: UIColor, severe: UIColor)?
  private var savedWaypointAnnotationManager: PointAnnotationManager?
  private var waypointCallout: WaypointCalloutView?
  private var mapTapDismissInstalled = false
  private var waypointCalloutShownAt: CFTimeInterval = 0
  private static var waypointCircleImages: [Int: UIImage] = [:]

  @objc var onLocationChange: RCTDirectEventBlock?
  @objc var onRouteProgressChange: RCTDirectEventBlock?
  @objc var onError: RCTDirectEventBlock?
  @objc var onCancelNavigation: RCTDirectEventBlock?
  @objc var onArrive: RCTDirectEventBlock?
  @objc var vehicleMaxHeight: NSNumber?
  @objc var vehicleMaxWidth: NSNumber?
  var pointAnnotationManager: PointAnnotationManager?
  var cacheManager: LRUCache<String,URL> = LRUCache<String,URL>(capacity: 10000)
  private var latestParticipants: [[String: Any]] = []
  private var didRequestInitialCameraFollow = false
  private enum UsernameSide {
    case right
    case left
  }
  private var usernameSideById: [String: UsernameSide] = [:]
  private var cameraChangeToken: Cancelable?
  private var markerLayoutRefreshScheduled = false
  private var resumeFollowWorkItem: DispatchWorkItem?
  private var didAttachMapInteractionObservers = false
  private let resumeFollowDelay: TimeInterval = 10
  private var lastJsLocation: CLLocation?
  private var lastJsLocationAt: TimeInterval = 0
  private var lastJsProgressAt: TimeInterval = 0
  private var activeRouteMeters: CLLocationDistance = 0
  private var arrivalTraveledMeters: CLLocationDistance = 0
  private var arrivalLastLocation: CLLocation?
  private var arrivalAnchorLocation: CLLocation?
  private var arrivalLastBearing: CLLocationDirection?
  private var gradualFraction = 0.0
  private var routeDistanceTraveled: CLLocationDistance = 0
  private var latestDistanceRemaining = Double.nan
  private var lastFractionSample = -1.0
  private var progressSnappedAtStart = false
  private var finalArrivalEmitted = false
  private let finalArrivalRadius: CLLocationDistance = 50
  /// Share of the route the puck must drive before a nearby destination can finish the trip.
  private let minimumRouteCovered = 0.85
  /// A single progress jump this large, before the route is underway, is a round-trip snap.
  private let arrivalProgressJump = 0.5
  private let participantAvatarSide: CGFloat = 60
  private var previewMapView: MapView?
  private var previewCenter: CLLocationCoordinate2D?
  private var previewCameraApplied = false
  private var previewStyleToken: Cancelable?
  private var previewErrorToken: Cancelable?
  private var previewStyleAttempts = 0
  private var mapStyleFailureNotified = false
  private var navigationStyleRetried = false
  private var navigationRevealTokens: [Cancelable] = []
  private var previewStyleWatchdog: DispatchWorkItem?
  private var locationTimeoutWork: DispatchWorkItem?
  private var routeTimeoutWork: DispatchWorkItem?
  private var navigationStillLoadingWork: DispatchWorkItem?
  private var connectorRequestId = 0
  private var directionsWaitWork: DispatchWorkItem?
  private var toastView: UIView?

  override init(frame: CGRect) {
    self.embedded = false
    self.embedding = false
    super.init(frame: frame)
    backgroundColor = UIColor(red: 0.93, green: 0.91, blue: 0.86, alpha: 1)
    ParticipantsManager.shared?.delegate = self
  }

  required init?(coder aDecoder: NSCoder) {
    fatalError("init(coder:) has not been implemented")
  }

  public override func layoutSubviews() {
    super.layoutSubviews()

    if previewMapView == nil, window != nil, navViewController == nil {
      showPreviewMap(centeredOn: previewCenter)
    }

    if navigationStopped {
      navViewController?.view.frame = bounds
    } else if navViewController == nil && !embedding && !embedded {
      embed()
    } else {
      navViewController?.view.frame = bounds
    }
    previewMapView?.frame = bounds
    positionToast()

    if hideStatusView {
      updateStatusViewVisibility()
    }
    if let navigationView = navViewController?.navigationView {
      updateResumeButton(on: navigationView)
    }
  }

  func participantsDidUpdate(_ list: [[String: Any]]) {
    updateParticipantsOnMap(list)
  }

  public override func removeFromSuperview() {
    stopNavigation()
    super.removeFromSuperview()
    NotificationCenter.default.removeObserver(self, name: .navigationSettingsDidChange, object: nil)
    removePreviewMap()
    NotificationCenter.default.removeObserver(self, name: .navigationCameraStateDidChange, object: nil)
  }

  /// Stops guidance, location updates, and connector work. Safe to call more than once.
  /// A new view instance is required to navigate again.
  @objc func stopNavigation() {
    guard !navigationStopped else { return }
    navigationStopped = true
    waitingForConnectorLocation = false
    connectorLocationManager.stopUpdatingLocation()
    connectorLocationManager.delegate = nil
    cancelStartupTimeouts()
    cancelAutoResume()
    cameraChangeToken?.cancel()
    cameraChangeToken = nil
    navViewController?.navigationService.stop()
    if let controller = navViewController {
      controller.willMove(toParent: nil)
      controller.view.removeFromSuperview()
      controller.removeFromParent()
      navViewController = nil
    }
    if let carPlayNavigation = UIApplication.shared.delegate as? MapboxCarPlayNavigationDelegate {
      carPlayNavigation.endNavigation()
    }
    embedding = false
    embedded = true
  }

  private func makeRouteOptions() -> NavigationRouteOptions? {
    guard startOrigin.count == 2 && destination.count == 2 else { return nil }

    let originWaypoint = Waypoint(coordinate: CLLocationCoordinate2D(latitude: startOrigin[1] as! CLLocationDegrees, longitude: startOrigin[0] as! CLLocationDegrees))
    var waypointsArray = [originWaypoint]
    waypointsArray.append(contentsOf: waypoints)

    let destinationWaypoint = Waypoint(coordinate: CLLocationCoordinate2D(latitude: destination[1] as! CLLocationDegrees, longitude: destination[0] as! CLLocationDegrees), name: destinationTitle as String)
    waypointsArray.append(destinationWaypoint)

    let profile: MBDirectionsProfileIdentifier
    switch travelMode {
      case "cycling":
        profile = .cycling
      case "walking":
        profile = .walking
      case "driving-traffic":
        profile = .automobileAvoidingTraffic
      default:
        profile = .automobile
    }

    let options = NavigationRouteOptions(waypoints: waypointsArray, profileIdentifier: profile)
    let locale = self.language.replacingOccurrences(of: "-", with: "_")
    options.locale = Locale(identifier: locale)
    options.distanceMeasurementSystem = distanceUnit == "imperial" ? .imperial : .metric
    if customizedRoute {
      options.refreshingEnabled = false
    }
    return options
  }

  private func embed() {
    guard !navigationStopped else { return }
    guard let options = makeRouteOptions() else { return }

    let originCoordinate = CLLocationCoordinate2D(
      latitude: startOrigin[1] as! CLLocationDegrees,
      longitude: startOrigin[0] as! CLLocationDegrees
    )
    showPreviewMap(centeredOn: originCoordinate)

    let savedResponse = directionsResponse as String
    if customizedRoute && savedResponse.isEmpty {
      if directionsWaitWork == nil {
        let work = DispatchWorkItem { [weak self] in
          guard let self,
                self.customizedRoute,
                (self.directionsResponse as String).isEmpty,
                self.navViewController == nil else { return }
          self.showToast("Waiting for the saved route. The map stays visible.")
        }
        directionsWaitWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 12, execute: work)
      }
      return
    }

    embedding = true

    if customizedRoute {
      do {
        let response = try indexedRoute(from: savedResponse, options: options)
        startCustomDrive(saved: response, options: options)
      } catch {
        reportStartupProblem(error.localizedDescription)
        embedding = false
        embedded = true
      }
      return
    }

    scheduleRouteTimeout(message: "Still looking for a route. The map stays visible.")
    Directions.shared.calculateRoutes(options: options) { [weak self] result in
      DispatchQueue.main.async {
        guard let strongSelf = self else { return }

        strongSelf.cancelRouteTimeout()
        switch result {
          case .failure(let error):
            strongSelf.reportStartupProblem(error.localizedDescription)
            strongSelf.embedding = false
            strongSelf.embedded = true
          case .success(let response):
            strongSelf.beginNavigation(with: response)
        }
      }
    }
  }

  private func beginNavigation(with response: IndexedRouteResponse) {
    guard !navigationStopped, navViewController == nil else { return }
    guard let parentVC = parentViewController else {
      embedding = false
      return
    }

    indexedRouteResponse = response
    resetArrivalProgress(distance: response.currentRoute?.distance ?? 0)
    let navigationOptions = NavigationOptions(simulationMode: shouldSimulateRoute ? .always : .never)
    let vc = NavigationViewController(for: response, navigationOptions: navigationOptions)

    NavigationSettings.shared.voiceMuted = mute
    NavigationSettings.shared.distanceUnit = distanceUnit == "imperial" ? .mile : .kilometer
    vc.delegate = self

    // Load the map only after this controller has a parent. showsEndOfRouteFeedback
    // loads the view immediately, and doing that beforehand creates the map off-screen.
    parentVC.addChild(vc)
    vc.view.frame = bounds
    if let preview = previewMapView {
      insertSubview(vc.view, belowSubview: preview)
    } else {
      addSubview(vc.view)
    }
    vc.didMove(toParent: parentVC)
    vc.shouldManageApplicationIdleTimer = false
    navViewController = vc
    applyNavigationChrome()
    updateStatusViewVisibility()
    installWaypointCalloutDismiss()
    observePausedCameraForAutoResume()

    embedding = false
    embedded = true
    frameNavigationCamera(on: vc)

    if let carPlayNavigation = UIApplication.shared.delegate as? MapboxCarPlayNavigationDelegate {
      carPlayNavigation.startNavigation(with: self)
    }

    if guidingOnConnector {
      applyConnectorLineColor()
      drawSavedDriveLineWhenReady()
    }

    revealNavigationMap(of: vc)
  }

  /// Shows the navigation day map while a route or location fix is still being resolved.
  /// Guidance stays off until beginNavigation.
  private func showPreviewMap(centeredOn origin: CLLocationCoordinate2D?) {
    if let origin {
      previewCenter = origin
    }
    let mapView: MapView
    if let existing = previewMapView {
      mapView = existing
      mapView.frame = bounds
    } else {
      let created = MapView(
        frame: bounds,
        mapInitOptions: MapInitOptions(styleURI: .navigationDay)
      )
      created.autoresizingMask = [.flexibleWidth, .flexibleHeight]
      insertSubview(created, at: 0)
      previewMapView = created
      mapView = created
      previewCameraApplied = false
      previewStyleToken = created.mapboxMap.onNext(event: .styleLoaded) { [weak self, weak created] _ in
        self?.previewStyleWatchdog?.cancel()
        self?.framePreviewMap(created)
      }
      previewErrorToken = created.mapboxMap.onEvery(event: .mapLoadingError) { [weak self] event in
        guard case .style = event.payload?.error else { return }
        DispatchQueue.main.async {
          self?.recoverPreviewStyle()
        }
      }
      let watchdog = DispatchWorkItem { [weak self] in
        self?.recoverPreviewStyle()
      }
      previewStyleWatchdog = watchdog
      DispatchQueue.main.asyncAfter(deadline: .now() + 12, execute: watchdog)
    }
    if mapView.mapboxMap.style.isLoaded {
      framePreviewMap(mapView)
    }
    applyMapOrnaments(on: mapView)
  }

  /// Applies visibility after the navigation controller is on screen.
  /// `showsReportFeedback` also hides the report button and the end-of-route sheet,
  /// so those two props are applied again afterwards.
  private func applyNavigationChrome() {
    applyMapOrnaments(on: previewMapView)
    guard let controller = navViewController else { return }
    controller.showsContinuousAlternatives = showContinuousAlternatives
    controller.showsReportFeedback = showsReportFeedback
    controller.showsEndOfRouteFeedback = showsEndOfRouteFeedback
    if let buttons = controller.floatingButtons {
      if overviewButton == nil, !buttons.isEmpty {
        overviewButton = buttons[0]
      }
      if reportButton == nil, buttons.count >= 3 {
        reportButton = buttons[2]
      }
    }
    reportButton?.isHidden = !showReportButton
    applyAlternativeRouteButton()
    controller.navigationView.bottomBannerContainerView.isHidden = !showBottomBanner
    updateResumeButton(on: controller.navigationView)
    applyMapOrnaments(on: controller.navigationMapView?.mapView)
  }

  /// The overview control is the Show Alternative Route button.
  /// iOS hides it while the camera is already in overview, so re-apply after that.
  private func applyAlternativeRouteButton() {
    if overviewButton == nil, let buttons = navViewController?.floatingButtons, !buttons.isEmpty {
      overviewButton = buttons[0]
    }
    overviewButton?.isHidden = !showContinuousAlternatives
    overviewButton?.isUserInteractionEnabled = showContinuousAlternatives
  }

  /// The SDK pins Resume to the banner top, so hiding the banner leaves it floating.
  /// Keep it above the banner, or 20pt from the bottom when the banner is hidden.
  private func updateResumeButton(on navigationView: NavigationView) {
    guard let button = navigationView.subviews.compactMap({ $0 as? ResumeButton }).first else { return }
    styleResumeButton(button)
    let foreign = navigationView.constraints.filter { constraint in
      guard constraint !== resumeButtonBottomConstraint else { return false }
      let pinsButtonBottom =
        ((constraint.firstItem as? UIView) === button && constraint.firstAttribute == .bottom)
        || ((constraint.secondItem as? UIView) === button && constraint.secondAttribute == .bottom)
      return pinsButtonBottom
    }
    let target: NSLayoutYAxisAnchor = showBottomBanner
      ? navigationView.bottomBannerContainerView.topAnchor
      : navigationView.bottomAnchor
    let spacing: CGFloat = showBottomBanner ? -10 : -20
    if foreign.isEmpty,
       let current = resumeButtonBottomConstraint,
       current.isActive,
       current.constant == spacing,
       current.secondAnchor === target {
      return
    }
    foreign.forEach { $0.isActive = false }
    resumeButtonBottomConstraint?.isActive = false
    let constraint = button.bottomAnchor.constraint(equalTo: target, constant: spacing)
    constraint.isActive = true
    resumeButtonBottomConstraint = constraint
  }

  private func styleResumeButton(_ button: ResumeButton) {
    let imageView = button.subviews.compactMap { $0 as? UIImageView }.first
    let label = button.subviews.compactMap { $0 as? UILabel }.first
    label?.text = "Re-center"
    imageView?.image = Self.androidRecenterImage
    imageView?.contentMode = .scaleAspectFit
    imageView?.tintColor = button.tintColor
    if imageView?.constraints.contains(where: { $0.identifier == "recenter-center-y" }) != true {
      let imageCenter = imageView?.centerYAnchor.constraint(equalTo: button.centerYAnchor)
      imageCenter?.identifier = "recenter-center-y"
      imageCenter?.isActive = true
      let labelCenter = label?.centerYAnchor.constraint(equalTo: button.centerYAnchor)
      labelCenter?.identifier = "recenter-center-y"
      labelCenter?.isActive = true
    }
  }

  /// Same arrow as Android `mapbox_ic_recenter` (24×24 viewport).
  private static let androidRecenterImage: UIImage = {
    let size = CGSize(width: 24, height: 24)
    let format = UIGraphicsImageRendererFormat()
    format.scale = UIScreen.main.scale
    let image = UIGraphicsImageRenderer(size: size, format: format).image { _ in
      let path = UIBezierPath()
      path.move(to: CGPoint(x: 12, y: 2))
      path.addLine(to: CGPoint(x: 4.5, y: 20.29))
      path.addLine(to: CGPoint(x: 5.21, y: 21))
      path.addLine(to: CGPoint(x: 12, y: 18))
      path.addLine(to: CGPoint(x: 18.79, y: 21))
      path.addLine(to: CGPoint(x: 19.5, y: 20.29))
      path.close()
      UIColor.black.setFill()
      path.fill()
    }
    return image.withRenderingMode(.alwaysTemplate)
  }()

  private func applyMapOrnaments(on mapView: MapView?) {
    guard let mapView else { return }
    var options = mapView.ornaments.options
    options.logo.visibility = showMapboxLogo ? .visible : .hidden
    options.attributionButton.visibility = showAttributionButton ? .visible : .hidden
    mapView.ornaments.options = options
  }

  /// A saved route opens in overview so the whole line is visible. Live guidance
  /// still follows the puck.
  private func frameNavigationCamera(on controller: NavigationViewController) {
    guard let camera = controller.navigationMapView?.navigationCamera else { return }
    if customizedRoute && !guidingOnConnector {
      camera.moveToOverview()
      return
    }
    camera.follow()
  }

  private func framePreviewMap(_ mapView: MapView?) {
    guard !previewCameraApplied, let mapView, let previewCenter else { return }
    previewCameraApplied = true
    mapView.mapboxMap.setCamera(to: CameraOptions(center: previewCenter, zoom: 13))
  }

  /// Drops the preview once the navigation map has something to show, so the
  /// handoff does not pass through an empty view.
  private func revealNavigationMap(of navigationViewController: NavigationViewController) {
    guard previewMapView != nil else { return }
    guard let map = navigationViewController.navigationMapView?.mapView.mapboxMap else {
      reportStartupProblem("Navigation couldn't be displayed. The map stays on screen.")
      return
    }
    let reveal = { [weak self] () -> Void in
      self?.removePreviewMap()
    }
    // mapLoaded waits until every visible tile has rendered. The navigation map
    // sits under the preview, so that event is delayed for several seconds and
    // the preview stays on screen after guidance is already ready. The style
    // load is enough to avoid uncovering an empty Metal view.
    if map.style.isLoaded {
      DispatchQueue.main.async(execute: reveal)
    }
    navigationRevealTokens = [
      map.onNext(event: .styleLoaded) { _ in
        DispatchQueue.main.async(execute: reveal)
      },
      map.onNext(event: .mapLoaded) { _ in
        DispatchQueue.main.async(execute: reveal)
      },
      map.onEvery(event: .mapLoadingError) { [weak self] event in
        guard case .style = event.payload?.error else { return }
        DispatchQueue.main.async {
          self?.recoverNavigationStyle(on: map)
        }
      },
    ]
    let stillLoading = DispatchWorkItem { [weak self] in
      guard let self, self.previewMapView != nil, self.navViewController != nil else { return }
      self.showToast("Navigation is still loading. The map stays visible.")
    }
    navigationStillLoadingWork = stillLoading
    DispatchQueue.main.asyncAfter(deadline: .now() + 15, execute: stillLoading)
  }

  private func recoverNavigationStyle(on map: MapboxMap) {
    guard previewMapView != nil else { return }
    if !navigationStyleRetried {
      navigationStyleRetried = true
      showToast("The navigation map failed to load. Retrying.")
      map.loadStyleURI(.navigationDay)
      return
    }
    reportStartupProblem("The navigation map couldn't load. The preview map stays on screen.")
  }

  private func removePreviewMap() {
    navigationRevealTokens.forEach { $0.cancel() }
    navigationRevealTokens.removeAll()
    previewStyleToken?.cancel()
    previewStyleToken = nil
    previewErrorToken?.cancel()
    previewErrorToken = nil
    previewStyleWatchdog?.cancel()
    previewStyleWatchdog = nil
    navigationStillLoadingWork?.cancel()
    navigationStillLoadingWork = nil
    previewMapView?.removeFromSuperview()
    previewMapView = nil
  }

  private func recoverPreviewStyle() {
    guard let mapView = previewMapView, !mapView.mapboxMap.style.isLoaded else { return }
    if previewStyleAttempts >= 3 {
      if !mapStyleFailureNotified {
        mapStyleFailureNotified = true
        reportStartupProblem("Couldn't load the map. Check your connection.")
      }
      let retry = DispatchWorkItem { [weak self] in
        guard let self, let mapView = self.previewMapView, !mapView.mapboxMap.style.isLoaded else { return }
        self.previewStyleAttempts = 0
        self.recoverPreviewStyle()
      }
      previewStyleWatchdog = retry
      DispatchQueue.main.asyncAfter(deadline: .now() + 15, execute: retry)
      return
    }
    previewStyleAttempts += 1
    if !mapStyleFailureNotified {
      showToast("Map is taking a while to load. Retrying.")
    }
    mapView.mapboxMap.loadStyleURI(.navigationDay) { [weak self] result in
      if case .failure = result {
        self?.recoverPreviewStyle()
      }
    }
  }

  private func reportStartupProblem(_ message: String) {
    onError?(["message": message])
    showToast(message)
  }

  private func showToast(_ message: String) {
    toastView?.removeFromSuperview()
    let label = UILabel()
    label.text = message
    label.textColor = .white
    label.font = .systemFont(ofSize: 14, weight: .semibold)
    label.numberOfLines = 0
    label.textAlignment = .center
    let container = UIView()
    container.backgroundColor = UIColor(white: 0.12, alpha: 0.92)
    container.layer.cornerRadius = 12
    container.clipsToBounds = true
    container.addSubview(label)
    label.translatesAutoresizingMaskIntoConstraints = false
    NSLayoutConstraint.activate([
      label.leadingAnchor.constraint(equalTo: container.leadingAnchor, constant: 14),
      label.trailingAnchor.constraint(equalTo: container.trailingAnchor, constant: -14),
      label.topAnchor.constraint(equalTo: container.topAnchor, constant: 10),
      label.bottomAnchor.constraint(equalTo: container.bottomAnchor, constant: -10),
    ])
    addSubview(container)
    toastView = container
    positionToast()
    DispatchQueue.main.asyncAfter(deadline: .now() + 4) { [weak container] in
      container?.removeFromSuperview()
    }
  }

  private func positionToast() {
    guard let toastView else { return }
    let width = min(bounds.width - 32, 340)
    let height = toastView.systemLayoutSizeFitting(
      CGSize(width: width, height: UIView.layoutFittingCompressedSize.height),
      withHorizontalFittingPriority: .required,
      verticalFittingPriority: .fittingSizeLevel
    ).height
    toastView.frame = CGRect(
      x: (bounds.width - width) / 2,
      y: max(bounds.height - height - 48, 24),
      width: width,
      height: max(height, 44)
    )
  }

  private func scheduleLocationTimeout() {
    locationTimeoutWork?.cancel()
    let work = DispatchWorkItem { [weak self] in
      guard let self, self.waitingForConnectorLocation else { return }
      self.beginSavedDriveBecauseLocationUnavailable("Location is unavailable. Starting the saved route.")
    }
    locationTimeoutWork = work
    DispatchQueue.main.asyncAfter(deadline: .now() + 12, execute: work)
  }

  private func cancelLocationTimeout() {
    locationTimeoutWork?.cancel()
    locationTimeoutWork = nil
  }

  private func beginSavedDriveBecauseLocationUnavailable(_ message: String) {
    cancelLocationTimeout()
    waitingForConnectorLocation = false
    guard navViewController == nil, let saved = savedDriveResponse else { return }
    showToast(message)
    beginNavigation(with: saved)
  }

  private func scheduleRouteTimeout(message: String) {
    routeTimeoutWork?.cancel()
    let work = DispatchWorkItem { [weak self] in
      guard let self, self.navViewController == nil else { return }
      self.showToast(message)
    }
    routeTimeoutWork = work
    DispatchQueue.main.asyncAfter(deadline: .now() + 20, execute: work)
  }

  private func cancelRouteTimeout() {
    routeTimeoutWork?.cancel()
    routeTimeoutWork = nil
  }

  private func cancelStartupTimeouts() {
    cancelLocationTimeout()
    cancelRouteTimeout()
    navigationStillLoadingWork?.cancel()
    navigationStillLoadingWork = nil
    previewStyleWatchdog?.cancel()
    previewStyleWatchdog = nil
    directionsWaitWork?.cancel()
    directionsWaitWork = nil
  }

  private func indexedRoute(from json: String, options: NavigationRouteOptions) throws -> IndexedRouteResponse {
    guard let data = json.data(using: .utf8) else {
      throw navigationError("directionsResponse is not valid text")
    }

    let formats: [RouteShapeFormat] = [.polyline6, .polyline]
    var lastError: Error = navigationError("Unable to read directionsResponse")

    let credentials = Directions.shared.credentials
    for format in formats {
      options.shapeFormat = format
      let decoder = JSONDecoder()
      decoder.userInfo[.options] = options
      decoder.userInfo[.credentials] = credentials

      if let response = try? decoder.decode(RouteResponse.self, from: data),
         let routes = response.routes,
         !routes.isEmpty {
        return IndexedRouteResponse(routeResponse: response, routeIndex: 0)
      }

      if let route = try? decoder.decode(Route.self, from: data) {
        return wrap(route: route, options: options, credentials: credentials)
      }

      if let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
         let routes = object["routes"] as? [[String: Any]],
         let first = routes.first,
         let routeData = try? JSONSerialization.data(withJSONObject: first),
         let route = try? decoder.decode(Route.self, from: routeData) {
        return wrap(route: route, options: options, credentials: credentials)
      }

      options.shapeFormat = format
      let reportingDecoder = JSONDecoder()
      reportingDecoder.userInfo[.options] = options
      reportingDecoder.userInfo[.credentials] = credentials
      do {
        _ = try reportingDecoder.decode(RouteResponse.self, from: data)
        lastError = navigationError("directionsResponse does not contain a route")
      } catch {
        lastError = error
      }
    }

    throw lastError
  }

  private func wrap(route: Route, options: NavigationRouteOptions, credentials: Credentials) -> IndexedRouteResponse {
    let response = RouteResponse(
      httpResponse: nil,
      identifier: "customized-route",
      routes: [route],
      waypoints: options.waypoints,
      options: .route(options),
      credentials: credentials
    )
    return IndexedRouteResponse(routeResponse: response, routeIndex: 0)
  }

  private func waypointTitle(name: String?, coordinate: CLLocationCoordinate2D) -> String {
    let trimmed = name?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
    if !trimmed.isEmpty, Int(trimmed) == nil {
      return trimmed
    }
    return String(format: "%.5f, %.5f", coordinate.latitude, coordinate.longitude)
  }

  private func installWaypointCalloutDismiss() {
    guard !mapTapDismissInstalled,
          let navigationMap = navViewController?.navigationMapView else { return }
    mapTapDismissInstalled = true
    // The map's single-tap recognizer waits for a double tap to fail, so it
    // fires after the callout opens and was dismissing it immediately.
    navigationMap.mapViewTapGestureRecognizer.addTarget(
      self,
      action: #selector(dismissWaypointCalloutFromMapTap)
    )
  }

  @objc private func dismissWaypointCalloutFromMapTap() {
    if waypointCalloutShownAt > 0, CACurrentMediaTime() - waypointCalloutShownAt < 0.05 {
      return
    }
    dismissWaypointCallout()
  }

  private func dismissWaypointCallout() {
    guard let callout = waypointCallout else { return }
    navViewController?.navigationMapView?.mapView.viewAnnotations.remove(callout)
    waypointCallout = nil
  }

  private func presentWaypointCallout(_ title: String, at coordinate: CLLocationCoordinate2D) {
    guard let mapView = navViewController?.navigationMapView?.mapView else { return }
    dismissWaypointCallout()
    waypointCalloutShownAt = CACurrentMediaTime()
    let callout = WaypointCalloutView(text: title)
    let options = ViewAnnotationOptions(
      geometry: Point(coordinate),
      width: callout.bounds.width,
      height: callout.bounds.height,
      allowOverlap: true,
      visible: true,
      anchor: .bottom,
      offsetY: 8,
      selected: true
    )
    do {
      try mapView.viewAnnotations.add(callout, options: options)
      waypointCallout = callout
    } catch {
      NSLog("Waypoint callout failed: %@", error.localizedDescription)
    }
  }

  private func navigationError(_ message: String) -> NSError {
    NSError(domain: "MapboxNavigation", code: 0, userInfo: [NSLocalizedDescriptionKey: message])
  }

  public func navigationViewController(_ navigationViewController: NavigationViewController, didUpdate progress: RouteProgress, with location: CLLocation, rawLocation: CLLocation) {
    if guidingOnConnector, let origin = savedDriveOptions?.waypoints.first?.coordinate {
      let originLocation = CLLocation(latitude: origin.latitude, longitude: origin.longitude)
      if rawLocation.distance(from: originLocation) <= originArrivalRadius {
        switchToSavedDrive()
      } else {
        keepSavedDriveLineBelowWaypoints()
      }
    }
    syncSavedWaypointMarkers()
    followCameraForDriveStart()
    noteRouteProgress(progress)
    recordArrivalMovement(location)
    maybeEmitRouteCompletion(at: location)
    let now = Date().timeIntervalSince1970
    let movedEnough = lastJsLocation.map { location.distance(from: $0) >= 25 } ?? true
    if movedEnough && now - lastJsLocationAt >= 10 {
      lastJsLocationAt = now
      lastJsLocation = location
      onLocationChange?([
        "longitude": location.coordinate.longitude,
        "latitude": location.coordinate.latitude,
        "heading": 0,
        "accuracy": location.horizontalAccuracy.magnitude
      ])
    }
    if now - lastJsProgressAt >= 8 {
      lastJsProgressAt = now
      onRouteProgressChange?([
        "distanceTraveled": progress.distanceTraveled,
        "durationRemaining": progress.durationRemaining,
        "fractionTraveled": progress.fractionTraveled,
        "distanceRemaining": progress.distanceRemaining
      ])
    }
  }

  public func navigationViewControllerDidDismiss(_ navigationViewController: NavigationViewController, byCanceling canceled: Bool) {
    if (!canceled) {
      return;
    }
    onCancelNavigation?(["message": "Navigation Cancel"]);
  }

  public func navigationViewController(_ navigationViewController: NavigationViewController, shouldRerouteFrom location: CLLocation) -> Bool {
    if customizedRoute {
      return guidingOnConnector
    }
    return true
  }

  public func navigationViewController(_ navigationViewController: NavigationViewController, shouldProactivelyRerouteFrom location: CLLocation, to route: Route, completion: @escaping () -> Void) {
    if !customizedRoute || guidingOnConnector {
      completion()
    }
  }

  public func navigationViewController(_ navigationViewController: NavigationViewController, didSelect waypoint: Waypoint) {
    presentWaypointCallout(waypointTitle(name: waypoint.name, coordinate: waypoint.coordinate), at: waypoint.coordinate)
  }

  public func navigationViewController(_ navigationViewController: NavigationViewController, didAdd finalDestinationAnnotation: PointAnnotation, pointAnnotationManager: PointAnnotationManager) {
    pointAnnotationManager.delegate = self
  }

  public func annotationManager(_ manager: AnnotationManager, didDetectTappedAnnotations annotations: [Annotation]) {
    guard let annotation = annotations.first as? PointAnnotation else { return }
    let coordinate = annotation.point.coordinates
    let title = annotation.userInfo?["title"] as? String
      ?? waypointTitle(name: destinationTitle as String, coordinate: coordinate)
    presentWaypointCallout(title, at: coordinate)
  }

  public func navigationViewController(_ navigationViewController: NavigationViewController, didArriveAt waypoint: Waypoint) -> Bool {
    if guidingOnConnector {
      switchToSavedDrive()
      return false
    }
    // Stops along the route do not finish the drive. A round trip also arrives
    // at the destination coordinate as soon as guidance starts.
    let isFinalLeg = navigationViewController.navigationService.routeProgress.isFinalLeg
    maybeEmitRouteCompletion(
      at: CLLocation(latitude: waypoint.coordinate.latitude, longitude: waypoint.coordinate.longitude),
      sdkReportsFinalArrival: isFinalLeg
    )
    return true
  }

  private func resetArrivalProgress(distance: CLLocationDistance) {
    activeRouteMeters = distance
    arrivalTraveledMeters = 0
    arrivalLastLocation = nil
    arrivalAnchorLocation = nil
    arrivalLastBearing = nil
    gradualFraction = 0
    routeDistanceTraveled = 0
    latestDistanceRemaining = .nan
    lastFractionSample = -1
    progressSnappedAtStart = false
    finalArrivalEmitted = false
  }

  private func noteRouteProgress(_ progress: RouteProgress) {
    guard !guidingOnConnector, !finalArrivalEmitted, activeRouteMeters > 0 else { return }
    let traveled = progress.distanceTraveled
    let remaining = progress.distanceRemaining
    let reportedTotal = traveled + remaining
    let tolerance = max(30.0, activeRouteMeters * 0.25)
    guard abs(reportedTotal - activeRouteMeters) <= tolerance else { return }
    let fraction = min(max(progress.fractionTraveled, 0), 1)
    if lastFractionSample < 0 {
      lastFractionSample = fraction
      progressSnappedAtStart = fraction >= arrivalProgressJump
      if !progressSnappedAtStart {
        latestDistanceRemaining = remaining
        routeDistanceTraveled = traveled
      }
      return
    }
    let delta = fraction - lastFractionSample
    lastFractionSample = fraction
    guard !progressSnappedAtStart else { return }
    if delta >= arrivalProgressJump && gradualFraction < 0.5 {
      progressSnappedAtStart = true
      return
    }
    if delta > 0 && delta < arrivalProgressJump {
      gradualFraction += delta
    }
    if traveled > routeDistanceTraveled {
      routeDistanceTraveled = traveled
    }
    latestDistanceRemaining = remaining
  }

  private func recordArrivalMovement(_ location: CLLocation) {
    arrivalLastLocation = location
    guard !guidingOnConnector else { return }
    guard let anchor = arrivalAnchorLocation else {
      arrivalAnchorLocation = location
      return
    }
    let step = location.distance(from: anchor)
    guard step >= 2 else { return }
    let bearing = arrivalBearing(from: anchor, to: location)
    if let lastBearing = arrivalLastBearing {
      var turn = abs(bearing - lastBearing)
      if turn > 180 { turn = 360 - turn }
      // A short reversal is GPS jitter, not progress along the route.
      if turn > 100 && step < 30 {
        arrivalLastBearing = bearing
        arrivalAnchorLocation = location
        return
      }
    }
    if step <= 1500 {
      arrivalTraveledMeters += step
    }
    arrivalLastBearing = bearing
    arrivalAnchorLocation = location
  }

  private func arrivalBearing(from: CLLocation, to: CLLocation) -> CLLocationDirection {
    let lat1 = from.coordinate.latitude * .pi / 180
    let lat2 = to.coordinate.latitude * .pi / 180
    let lngDelta = (to.coordinate.longitude - from.coordinate.longitude) * .pi / 180
    let y = sin(lngDelta) * cos(lat2)
    let x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(lngDelta)
    let degrees = atan2(y, x) * 180 / .pi
    return degrees < 0 ? degrees + 360 : degrees
  }

  private func maybeEmitRouteCompletion(at location: CLLocation, sdkReportsFinalArrival: Bool = false) {
    guard !finalArrivalEmitted, !guidingOnConnector, activeRouteMeters > 0, destination.count == 2 else { return }
    let destinationLocation = CLLocation(
      latitude: destination[1] as! CLLocationDegrees,
      longitude: destination[0] as! CLLocationDegrees
    )
    let coveredByProgress = !progressSnappedAtStart && (
      gradualFraction >= minimumRouteCovered ||
      routeDistanceTraveled >= activeRouteMeters * minimumRouteCovered
    )
    let remainingDone = !latestDistanceRemaining.isNaN && latestDistanceRemaining <= finalArrivalRadius
    let progressDone = coveredByProgress && (remainingDone || sdkReportsFinalArrival)
    let nearDestination = location.distance(from: destinationLocation) <= finalArrivalRadius
    let odometerDone = progressSnappedAtStart &&
      arrivalTraveledMeters >= activeRouteMeters * minimumRouteCovered &&
      nearDestination
    guard progressDone || odometerDone else { return }
    finalArrivalEmitted = true
    onArrive?([
      "name": destinationTitle as String,
      "longitude": destinationLocation.coordinate.latitude,
      "latitude": destinationLocation.coordinate.longitude,
    ])
  }

  private func startCustomDrive(saved: IndexedRouteResponse, options: NavigationRouteOptions) {
    savedDriveResponse = saved
    savedDriveOptions = options
    guidingOnConnector = false
    switchingToSavedDrive = false
    if shouldSimulateRoute {
      beginNavigation(with: saved)
      return
    }
    connectorLocationManager.delegate = self
    connectorLocationManager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
    let status = CLLocationManager.authorizationStatus()
    if status == .notDetermined {
      waitingForConnectorLocation = true
      locationTimeoutWork?.cancel()
      let work = DispatchWorkItem { [weak self] in
        guard let self, self.waitingForConnectorLocation, self.navViewController == nil else { return }
        self.showToast("Waiting for location permission. The map stays visible.")
      }
      locationTimeoutWork = work
      DispatchQueue.main.asyncAfter(deadline: .now() + 12, execute: work)
      connectorLocationManager.requestWhenInUseAuthorization()
      return
    }
    if status == .denied || status == .restricted {
      beginSavedDriveBecauseLocationUnavailable("Location is off. Starting the saved route.")
      return
    }
    waitingForConnectorLocation = true
    // A fresh requestLocation() often waits several seconds even when Core
    // Location already has a fix. Use that fix so the connector can start
    // while the preview map is still loading.
    if let cached = connectorLocationManager.location,
       -cached.timestamp.timeIntervalSinceNow < 120,
       cached.horizontalAccuracy >= 0,
       cached.horizontalAccuracy <= 200 {
      locationManager(connectorLocationManager, didUpdateLocations: [cached])
      return
    }
    scheduleLocationTimeout()
    connectorLocationManager.requestLocation()
  }

  @available(iOS 14.0, *)
  @available(iOS 14.0, *)
  public func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
    handleConnectorAuthorization()
  }

  public func locationManager(_ manager: CLLocationManager, didChangeAuthorization status: CLAuthorizationStatus) {
    handleConnectorAuthorization()
  }

  private func handleConnectorAuthorization() {
    guard waitingForConnectorLocation else { return }
    let status = CLLocationManager.authorizationStatus()
    if status == .authorizedAlways || status == .authorizedWhenInUse {
      scheduleLocationTimeout()
      connectorLocationManager.requestLocation()
    } else if status == .denied || status == .restricted {
      beginSavedDriveBecauseLocationUnavailable("Location is off. Starting the saved route.")
    }
  }

  public func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
    guard !navigationStopped, waitingForConnectorLocation,
          let location = locations.last,
          let saved = savedDriveResponse,
          let options = savedDriveOptions,
          let origin = options.waypoints.first?.coordinate else { return }
    waitingForConnectorLocation = false
    cancelLocationTimeout()
    let originLocation = CLLocation(latitude: origin.latitude, longitude: origin.longitude)
    if location.distance(from: originLocation) <= originArrivalRadius {
      beginNavigation(with: saved)
      return
    }
    requestConnector(from: location.coordinate, to: origin, saved: saved, driveOptions: options)
  }

  public func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
    guard !navigationStopped, waitingForConnectorLocation else { return }
    beginSavedDriveBecauseLocationUnavailable("Location is unavailable. Starting the saved route.")
  }

  private func requestConnector(from user: CLLocationCoordinate2D, to origin: CLLocationCoordinate2D, saved: IndexedRouteResponse, driveOptions: NavigationRouteOptions) {
    let userWaypoint = Waypoint(coordinate: user, name: "Current location")
    let originWaypoint = Waypoint(coordinate: origin, name: "Drive start")
    let connectorOptions = NavigationRouteOptions(waypoints: [userWaypoint, originWaypoint], profileIdentifier: driveOptions.profileIdentifier)
    connectorOptions.locale = driveOptions.locale
    connectorOptions.distanceMeasurementSystem = driveOptions.distanceMeasurementSystem
    connectorOptions.shapeFormat = .polyline6
    connectorRequestId += 1
    let requestId = connectorRequestId
    Directions.shared.calculateRoutes(options: connectorOptions) { [weak self] result in
      guard let self = self else { return }
      DispatchQueue.main.async {
        guard requestId == self.connectorRequestId, self.navViewController == nil else { return }
        self.cancelRouteTimeout()
        switch result {
        case .failure(let error):
          NSLog("Connector route failed: %@", error.localizedDescription)
          self.showToast("Couldn't get the connector route. Starting the saved route.")
          self.beginNavigation(with: saved)
        case .success(let response):
          self.guidingOnConnector = true
          self.beginNavigation(with: response)
        }
      }
    }
    let timeout = DispatchWorkItem { [weak self] in
      guard let self, requestId == self.connectorRequestId, self.navViewController == nil else { return }
      self.connectorRequestId += 1
      self.showToast("Connector route timed out. Starting the saved route.")
      self.beginNavigation(with: saved)
    }
    routeTimeoutWork?.cancel()
    routeTimeoutWork = timeout
    DispatchQueue.main.asyncAfter(deadline: .now() + 20, execute: timeout)
  }

  private func switchToSavedDrive() {
    guard guidingOnConnector, !switchingToSavedDrive,
          let saved = savedDriveResponse,
          let options = savedDriveOptions,
          let router = navViewController?.navigationService.router else { return }
    switchingToSavedDrive = true
    guidingOnConnector = false
    resetArrivalProgress(distance: saved.currentRoute?.distance ?? 0)
    restoreDriveRouteColor()
    router.updateRoute(with: saved, routeOptions: options) { [weak self] _ in
      DispatchQueue.main.async {
        self?.removeSavedDriveLine()
        if let route = saved.currentRoute {
          self?.navViewController?.navigationMapView?.showWaypoints(on: route)
        }
      }
    }
  }

  private func applyConnectorLineColor() {
    guard let mapView = navViewController?.navigationMapView else { return }
    if driveTrafficColors == nil {
      driveTrafficColors = (
        unknown: mapView.trafficUnknownColor,
        low: mapView.trafficLowColor,
        moderate: mapView.trafficModerateColor,
        heavy: mapView.trafficHeavyColor,
        severe: mapView.trafficSevereColor
      )
    }
    mapView.trafficUnknownColor = connectorColor
    mapView.trafficLowColor = connectorColor
    mapView.trafficModerateColor = connectorColor
    mapView.trafficHeavyColor = connectorColor
    mapView.trafficSevereColor = connectorColor
  }

  private func restoreDriveRouteColor() {
    guard let mapView = navViewController?.navigationMapView,
          let colors = driveTrafficColors else { return }
    mapView.trafficUnknownColor = colors.unknown
    mapView.trafficLowColor = colors.low
    mapView.trafficModerateColor = colors.moderate
    mapView.trafficHeavyColor = colors.heavy
    mapView.trafficSevereColor = colors.severe
  }

  private func drawSavedDriveLineWhenReady() {
    guard let mapView = navViewController?.navigationMapView?.mapView else { return }
    if mapView.mapboxMap.style.isLoaded {
      drawSavedDriveLine()
      return
    }
    mapView.mapboxMap.onNext(event: .styleLoaded) { [weak self] _ in
      self?.drawSavedDriveLine()
    }
  }

  private func drawSavedDriveLine() {
    guard guidingOnConnector,
          let shape = savedDriveResponse?.currentRoute?.shape,
          let map = navViewController?.navigationMapView?.mapView.mapboxMap else { return }
    do {
      if map.style.sourceExists(withId: savedDriveSourceId) {
        try map.style.updateGeoJSONSource(withId: savedDriveSourceId, geoJSON: .geometry(.lineString(shape)))
      } else {
        var source = GeoJSONSource()
        source.data = .geometry(.lineString(shape))
        try map.style.addSource(source, id: savedDriveSourceId)
      }
      try placeSavedDriveLine(on: map)
      showSavedWaypointMarkers()
      try placeSavedDriveLine(on: map)
    } catch {
      NSLog("Saved drive line failed: %@", error.localizedDescription)
    }
  }

  /// Matches `Expression.routeLineWidthExpression` used by the Navigation SDK route line.
  /// The visible route uses multiplier 1. The casing underneath uses 1.5.
  private static func routeLineWidth(multiplier: Double) -> MapboxMaps.Expression {
    Exp(.interpolate) {
      Exp(.linear)
      Exp(.zoom)
      RouteLineWidthByZoomLevel.multiplied(by: multiplier)
    }
  }

  private func savedDriveCasingLayer() -> LineLayer {
    var layer = LineLayer(id: savedDriveCasingLayerId)
    layer.source = savedDriveSourceId
    let casingColor = navViewController?.navigationMapView?.routeCasingColor
      ?? UIColor(red: 0.1843137255, green: 0.4784313725, blue: 0.7764705882, alpha: 1)
    layer.lineColor = .constant(StyleColor(casingColor))
    layer.lineWidth = .expression(Self.routeLineWidth(multiplier: 1.5))
    layer.lineCap = .constant(.round)
    layer.lineJoin = .constant(.round)
    return layer
  }

  private func savedDriveLineLayer() -> LineLayer {
    var layer = LineLayer(id: savedDriveLayerId)
    layer.source = savedDriveSourceId
    layer.lineColor = .constant(StyleColor(driveLineColor))
    layer.lineWidth = .expression(Self.routeLineWidth(multiplier: 1))
    layer.lineCap = .constant(.round)
    layer.lineJoin = .constant(.round)
    return layer
  }

  /// Lowest style layer that must stay above the saved drive line: maneuver arrows,
  /// numbered waypoint circles, and the destination pin.
  private func routeMarkerAnchorId(in map: MapboxMap) -> String? {
    let ids = map.style.allLayerIdentifiers.map(\.id)
    var candidates = ids.filter {
      $0.hasSuffix("_arrowStrokeLayer") ||
        $0.hasSuffix("_waypointCircleLayer") ||
        $0.hasSuffix("_waypointSymbolLayer")
    }
    if let pinLayerId = navViewController?.navigationMapView?.pointAnnotationManager?.layerId,
       ids.contains(pinLayerId) {
      candidates.append(pinLayerId)
    }
    if let markerLayerId = savedWaypointAnnotationManager?.layerId, ids.contains(markerLayerId) {
      candidates.append(markerLayerId)
    }
    return candidates.min { lhs, rhs in
      (ids.firstIndex(of: lhs) ?? .max) < (ids.firstIndex(of: rhs) ?? .max)
    }
  }

  private func placeSavedDriveLine(on map: MapboxMap) throws {
    let casing = savedDriveCasingLayer()
    let line = savedDriveLineLayer()
    let ids = map.style.allLayerIdentifiers.map(\.id)
    guard let anchor = routeMarkerAnchorId(in: map) else {
      if !map.style.layerExists(withId: savedDriveCasingLayerId) {
        try map.style.addLayer(casing)
      }
      if !map.style.layerExists(withId: savedDriveLayerId) {
        try map.style.addLayer(line)
      }
      return
    }
    let casingIndex = ids.firstIndex(of: savedDriveCasingLayerId)
    let lineIndex = ids.firstIndex(of: savedDriveLayerId)
    let anchorIndex = ids.firstIndex(of: anchor)
    if let casingIndex, let lineIndex, let anchorIndex,
       casingIndex < lineIndex, lineIndex < anchorIndex {
      return
    }
    if map.style.layerExists(withId: savedDriveLayerId) {
      try map.style.removeLayer(withId: savedDriveLayerId)
    }
    if map.style.layerExists(withId: savedDriveCasingLayerId) {
      try map.style.removeLayer(withId: savedDriveCasingLayerId)
    }
    try map.style.addLayer(casing, layerPosition: .below(anchor))
    try map.style.addLayer(line, layerPosition: .below(anchor))
  }

  private func keepSavedDriveLineBelowWaypoints() {
    guard guidingOnConnector,
          let map = navViewController?.navigationMapView?.mapView.mapboxMap,
          map.style.layerExists(withId: savedDriveLayerId) else { return }
    try? placeSavedDriveLine(on: map)
  }

  private func removeSavedDriveLine() {
    guard let map = navViewController?.navigationMapView?.mapView.mapboxMap else { return }
    if map.style.layerExists(withId: savedDriveLayerId) {
      try? map.style.removeLayer(withId: savedDriveLayerId)
    }
    if map.style.layerExists(withId: savedDriveCasingLayerId) {
      try? map.style.removeLayer(withId: savedDriveCasingLayerId)
    }
    if map.style.sourceExists(withId: savedDriveSourceId) {
      try? map.style.removeSource(withId: savedDriveSourceId)
    }
    removeSavedWaypointMarkers()
  }

  /// The active route during the connector has no intermediate stops, so the
  /// Navigation SDK does not draw the saved route's numbered waypoints.
  /// These markers restore that view and stay above the saved drive line.
  private func showSavedWaypointMarkers() {
    guard let mapView = navViewController?.navigationMapView?.mapView,
          let route = savedDriveResponse?.currentRoute else { return }
    let stops = route.legs.dropLast().compactMap { $0.destination }
    guard !stops.isEmpty else { return }
    if savedWaypointAnnotationManager == nil {
      let position: LayerPosition? = mapView.mapboxMap.style.layerExists(withId: savedDriveLayerId)
        ? .above(savedDriveLayerId) : nil
      let manager = mapView.annotations.makePointAnnotationManager(
        id: "saved-route-waypoints",
        layerPosition: position
      )
      manager.delegate = self
      manager.iconAllowOverlap = true
      manager.iconIgnorePlacement = true
      savedWaypointAnnotationManager = manager
    }
    savedWaypointAnnotationManager?.annotations = stops.enumerated().map { index, waypoint in
      var annotation = PointAnnotation(coordinate: waypoint.coordinate)
      let number = index + 1
      annotation.image = .init(image: Self.waypointCircleImage(number: number), name: "saved-waypoint-\(number)")
      annotation.iconAnchor = .center
      annotation.userInfo = ["title": waypointTitle(name: waypoint.name, coordinate: waypoint.coordinate)]
      return annotation
    }
  }

  private func removeSavedWaypointMarkers() {
    guard savedWaypointAnnotationManager != nil else { return }
    navViewController?.navigationMapView?.mapView.annotations.removeAnnotationManager(withId: "saved-route-waypoints")
    savedWaypointAnnotationManager = nil
  }

  private func syncSavedWaypointMarkers() {
    guard customizedRoute,
          let map = navViewController?.navigationMapView?.mapView.mapboxMap else { return }
    let sdkShowsWaypoints = map.style.allLayerIdentifiers.contains { $0.id.hasSuffix("_waypointCircleLayer") }
    if sdkShowsWaypoints {
      removeSavedWaypointMarkers()
    } else if savedWaypointAnnotationManager == nil {
      showSavedWaypointMarkers()
    }
  }

  private static func waypointCircleImage(number: Int) -> UIImage {
    if let cached = waypointCircleImages[number] { return cached }
    let diameter: CGFloat = 22
    let format = UIGraphicsImageRendererFormat()
    format.opaque = false
    let image = UIGraphicsImageRenderer(size: CGSize(width: diameter, height: diameter), format: format).image { _ in
      let rect = CGRect(x: 1, y: 1, width: diameter - 2, height: diameter - 2)
      let path = UIBezierPath(ovalIn: rect)
      UIColor(white: 0.93, alpha: 1).setFill()
      UIColor.black.setStroke()
      path.lineWidth = 1
      path.fill()
      path.stroke()
      let text = "\(number)" as NSString
      let font = UIFont.systemFont(ofSize: 11, weight: .semibold)
      let attributes: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: UIColor.black]
      let size = text.size(withAttributes: attributes)
      text.draw(
        at: CGPoint(x: (diameter - size.width) / 2, y: (diameter - size.height) / 2),
        withAttributes: attributes
      )
    }
    waypointCircleImages[number] = image
    return image
  }

  private func updateStatusViewVisibility() {
    StatusView.appearance().isHidden = hideStatusView
    StatusView.appearance().alpha = hideStatusView ? 0 : 1
    StatusView.appearance().isUserInteractionEnabled = !hideStatusView

    guard let navView = navViewController?.view else { return }
    for statusView in findStatusViews(in: navView) {
      statusView.isHidden = hideStatusView
      statusView.alpha = hideStatusView ? 0 : 1
      statusView.isUserInteractionEnabled = !hideStatusView
      if hideStatusView {
        statusView.removeFromSuperview()
      }
    }
  }

  private func findStatusViews(in view: UIView) -> [StatusView] {
    var result: [StatusView] = []
    for subview in view.subviews {
      if let statusView = subview as? StatusView {
        result.append(statusView)
      }
      result.append(contentsOf: findStatusViews(in: subview))
    }
    return result
  }

  private func observePausedCameraForAutoResume() {
    guard let camera = navViewController?.navigationMapView?.navigationCamera else { return }
    NotificationCenter.default.removeObserver(self, name: .navigationCameraStateDidChange, object: nil)
    NotificationCenter.default.addObserver(
      self,
      selector: #selector(navigationCameraStateDidChange(_:)),
      name: .navigationCameraStateDidChange,
      object: camera
    )
    attachMapInteractionObservers()
  }

  private func attachMapInteractionObservers() {
    guard !didAttachMapInteractionObservers,
          let mapView = navViewController?.navigationMapView?.mapView else { return }
    didAttachMapInteractionObservers = true
    for gesture in mapView.gestureRecognizers ?? [] {
      if gesture is UIPanGestureRecognizer
        || gesture is UIPinchGestureRecognizer
        || gesture is UIRotationGestureRecognizer
        || gesture is UITapGestureRecognizer
        || gesture is UILongPressGestureRecognizer {
        gesture.addTarget(self, action: #selector(mapInteractionDidChange(_:)))
      }
    }
  }

  @objc private func navigationCameraStateDidChange(_ notification: Notification) {
    guard let state = notification.userInfo?[NavigationCamera.NotificationUserInfoKey.state] as? NavigationCameraState else {
      return
    }
    switch state {
    case .following, .transitionToFollowing:
      cancelAutoResume()
    case .idle, .overview, .transitionToOverview:
      scheduleAutoResume()
    }
    DispatchQueue.main.async { [weak self] in
      self?.applyAlternativeRouteButton()
    }
  }

  @objc private func mapInteractionDidChange(_ gesture: UIGestureRecognizer) {
    switch gesture.state {
    case .began, .changed, .ended, .cancelled, .failed:
      scheduleAutoResume()
    default:
      break
    }
  }

  private func scheduleAutoResume() {
    if customizedRoute && !guidingOnConnector {
      return
    }
    guard let camera = navViewController?.navigationMapView?.navigationCamera else { return }
    switch camera.state {
    case .following, .transitionToFollowing:
      cancelAutoResume()
      return
    default:
      break
    }
    resumeFollowWorkItem?.cancel()
    let work = DispatchWorkItem { [weak self] in
      self?.resumeFollowingIfStillPaused()
    }
    resumeFollowWorkItem = work
    DispatchQueue.main.asyncAfter(deadline: .now() + resumeFollowDelay, execute: work)
  }

  private func resumeFollowingIfStillPaused() {
    resumeFollowWorkItem = nil
    guard let camera = navViewController?.navigationMapView?.navigationCamera else { return }
    switch camera.state {
    case .following, .transitionToFollowing:
      return
    default:
      camera.follow()
    }
  }

  private func cancelAutoResume() {
    resumeFollowWorkItem?.cancel()
    resumeFollowWorkItem = nil
  }

  private func followCameraForDriveStart() {
    if customizedRoute && !guidingOnConnector {
      return
    }
    guard !didRequestInitialCameraFollow else { return }
    guard let camera = navViewController?.navigationMapView?.navigationCamera else { return }
    switch camera.state {
    case .following:
      didRequestInitialCameraFollow = true
    case .transitionToFollowing:
      break
    default:
      didRequestInitialCameraFollow = true
      camera.follow()
    }
  }

  private struct ParticipantEntry {
    let user: [String: Any]
    let id: String
    let lat: Double
    let lng: Double
    let imageUrl: String
    let userName: String
  }

  private func distanceMeters(_ a: ParticipantEntry, _ b: ParticipantEntry) -> Double {
    let locationA = CLLocation(latitude: a.lat, longitude: a.lng)
    let locationB = CLLocation(latitude: b.lat, longitude: b.lng)
    return locationA.distance(from: locationB)
  }

  private func spreadOffset(index: Int, count: Int) -> [Double] {
    if count <= 1 {
      return [0.0, 0.0]
    }
    let angle = (2.0 * Double.pi * Double(index)) / Double(count)
    let radius = min(10.0, 4.0 + Double(count) * 1.5)
    let dx = cos(angle) * radius
    let dy = sin(angle) * radius
    return [dx, dy]
  }

  private func updateParticipantsOnMap(_ list: [[String: Any]], cameraOnly: Bool = false) {
    latestParticipants = list
    guard let mapView = navViewController?.navigationMapView else { return }
    if pointAnnotationManager == nil {
      pointAnnotationManager = mapView.mapView.annotations.makePointAnnotationManager()
    }
    if showUserName {
      observeCameraForMarkerLayout()
    }
    let participants: [ParticipantEntry] = list.compactMap { user in
      guard
        let id = user["id"] as? String,
        let lat = user["lat"] as? Double,
        let lng = user["lng"] as? Double
      else { return nil }
      let imageUrl = user["imageUrl"] as? String ?? ""
      let userName = (user["userName"] as? String) ?? (user["displayName"] as? String) ?? ""
      return ParticipantEntry(user: user, id: id, lat: lat, lng: lng, imageUrl: imageUrl, userName: userName)
    }

    let clusterThresholdMeters = 15.0
    var groups: [[ParticipantEntry]] = []
    for entry in participants {
      var placedInGroup = false
      for index in 0..<groups.count {
        if let first = groups[index].first, distanceMeters(entry, first) <= clusterThresholdMeters {
          groups[index].append(entry)
          placedInGroup = true
          break
        }
      }
      if !placedInGroup {
        groups.append([entry])
      }
    }

    var placed: [(entry: ParticipantEntry, spread: [Double])] = []
    for group in groups {
      let sortedGroup = group.sorted { $0.id < $1.id }
      let count = sortedGroup.count
      for (index, entry) in sortedGroup.enumerated() {
        placed.append((entry: entry, spread: spreadOffset(index: index, count: count)))
      }
    }
    let sides = showUserName ? usernameSides(for: placed) : [:]
    if showUserName && cameraOnly && sides == usernameSideById {
      return
    }
    if showUserName {
      usernameSideById = sides
    }

    var annotations: [PointAnnotation] = []
    for item in placed {
      let entry = item.entry
      let newCoordinate = CLLocationCoordinate2D(latitude: entry.lat, longitude: entry.lng)
      var annotation = PointAnnotation(id: entry.id, coordinate: newCoordinate)
      let avatarImage = resolvedAvatar(for: entry)
      let visibleName = showUserName ? entry.userName : ""
      let nameOnRight = (sides[entry.id] ?? .right) == .right
      if let marker = participantMarkerImage(avatar: avatarImage, userName: visibleName, nameOnRight: nameOnRight) {
        let hasName = !visibleName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        let sideKey = hasName ? (nameOnRight ? "right" : "left") : "avatar"
        annotation.image = .init(
          image: marker,
          name: "participant-\(entry.id)-\(avatarImage == nil ? "pending" : "photo")-\(sideKey)-60"
        )
        annotation.iconAnchor = .center
        annotation.iconOffset = item.spread
      }
      annotation.iconSize = 1
      annotation.userInfo = entry.user
      annotations.append(annotation)
    }
    self.pointAnnotationManager?.annotations = annotations
  }

  private func observeCameraForMarkerLayout() {
    guard cameraChangeToken == nil,
          let map = navViewController?.navigationMapView?.mapView.mapboxMap else { return }
    cameraChangeToken = map.onEvery(event: .cameraChanged) { [weak self] _ in
      self?.scheduleMarkerLayoutRefresh()
    }
  }

  private func scheduleMarkerLayoutRefresh() {
    guard showUserName, !markerLayoutRefreshScheduled else { return }
    markerLayoutRefreshScheduled = true
    DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) { [weak self] in
      guard let self = self else { return }
      self.markerLayoutRefreshScheduled = false
      self.updateParticipantsOnMap(self.latestParticipants, cameraOnly: true)
    }
  }

  private func usernameSides(for placed: [(entry: ParticipantEntry, spread: [Double])]) -> [String: UsernameSide] {
    var occupied: [CGRect] = []
    var sides: [String: UsernameSide] = [:]
    let ordered = placed.sorted { $0.entry.id < $1.entry.id }
    for item in ordered {
      let trimmed = limitedUserName(item.entry.userName)
      guard !trimmed.isEmpty, let pill = usernamePillSize(trimmed) else { continue }
      guard let center = markerScreenCenter(latitude: item.entry.lat, longitude: item.entry.lng, spread: item.spread) else {
        sides[item.entry.id] = usernameSideById[item.entry.id] ?? .right
        continue
      }
      let rightRect = usernamePillRect(center: center, pill: pill, nameOnRight: true)
      let leftRect = usernamePillRect(center: center, pill: pill, nameOnRight: false)
      let rightOverlap = occupied.reduce(CGFloat(0)) { $0 + overlapArea($1, rightRect) }
      let leftOverlap = occupied.reduce(CGFloat(0)) { $0 + overlapArea($1, leftRect) }
      let side = chooseUsernameSide(
        previous: usernameSideById[item.entry.id],
        rightOverlap: rightOverlap,
        leftOverlap: leftOverlap
      )
      sides[item.entry.id] = side
      occupied.append(side == .right ? rightRect : leftRect)
    }
    return sides
  }

  private func chooseUsernameSide(previous: UsernameSide?, rightOverlap: CGFloat, leftOverlap: CGFloat) -> UsernameSide {
    if let previous = previous {
      let previousOverlap = previous == .right ? rightOverlap : leftOverlap
      let otherOverlap = previous == .right ? leftOverlap : rightOverlap
      let other: UsernameSide = previous == .right ? .left : .right
      if previousOverlap <= 0 {
        return previous
      }
      if otherOverlap < previousOverlap {
        return other
      }
      return previous
    }
    if rightOverlap <= 0 { return .right }
    if leftOverlap <= 0 { return .left }
    return leftOverlap < rightOverlap ? .left : .right
  }

  private func overlapArea(_ a: CGRect, _ b: CGRect) -> CGFloat {
    let hit = a.insetBy(dx: -1, dy: -1).intersection(b.insetBy(dx: -1, dy: -1))
    if hit.isNull || hit.isEmpty || hit.width <= 0 || hit.height <= 0 {
      return 0
    }
    return hit.width * hit.height
  }

  private func markerScreenCenter(latitude: Double, longitude: Double, spread: [Double]) -> CGPoint? {
    guard let mapView = navViewController?.navigationMapView?.mapView,
          mapView.bounds.width > 1,
          mapView.bounds.height > 1 else { return nil }
    let coordinate = CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    let projected = mapView.mapboxMap.point(for: coordinate)
    if !projected.x.isFinite || !projected.y.isFinite { return nil }
    return CGPoint(x: projected.x + CGFloat(spread[0]), y: projected.y + CGFloat(spread[1]))
  }

  private func usernamePillRect(center: CGPoint, pill: CGSize, nameOnRight: Bool) -> CGRect {
    let gap: CGFloat = 8
    let top = center.y - (participantAvatarSide / 2)
    let x = nameOnRight
      ? center.x + (participantAvatarSide / 2) + gap
      : center.x - (participantAvatarSide / 2) - gap - pill.width
    return CGRect(x: x, y: top, width: pill.width, height: pill.height)
  }

  private func usernamePillSize(_ trimmedName: String) -> CGSize? {
    guard !trimmedName.isEmpty else { return nil }
    let font = UIFont.systemFont(ofSize: 14, weight: .semibold)
    let measured = (trimmedName as NSString).size(withAttributes: [.font: font])
    let textWidth = ceil(measured.width) + 2
    let textHeight = ceil(font.lineHeight)
    return CGSize(width: textWidth + 12, height: textHeight + 4)
  }

  func imageFromURI(_ uri: String, userId: String) -> UIImage? {
    if uri.hasPrefix("asset:/") {
      let name = uri.replacingOccurrences(of: "asset:/", with: "")
      return UIImage(named: name)
    } else if uri.hasPrefix("file://") {
      let path = uri.replacingOccurrences(of: "file://", with: "")
      return UIImage(contentsOfFile: path)
    } else {
      downloadImageToTemp(urlString: uri, userId: userId, completion: { [weak self, userId] result in
        DispatchQueue.main.async {
          guard let self = self else { return }
          switch result {
            case .success(let success):
              self.cacheManager.put(userId, value: success.1)
              self.updateParticipantsOnMap(self.latestParticipants)
            case .failure(let failure):
              print(failure.localizedDescription)
          }
        }
      })
    }
    return nil
  }

  private func resolvedAvatar(for entry: ParticipantEntry) -> UIImage? {
    if let cachedURL = cacheManager.get(entry.id), let cached = UIImage(contentsOfFile: cachedURL.path) {
      return cached
    }
    if !entry.imageUrl.isEmpty, let image = imageFromURI(entry.imageUrl, userId: entry.id) {
      return image.withRounded(radius: 10, borderWidth: 1, borderColor: UIColor.white)
    }
    return nil
  }

  private func participantMarkerImage(avatar: UIImage?, userName: String, nameOnRight: Bool = true) -> UIImage? {
    let trimmedName = limitedUserName(userName)
    let avatarSide = participantAvatarSide
    let roundedAvatar = avatar ?? placeholderAvatar(side: avatarSide)
    if trimmedName.isEmpty {
      return roundedAvatar
    }

    let horizontalPadding: CGFloat = 6
    let verticalPadding: CGFloat = 2
    let gap: CGFloat = 8
    let font = UIFont.systemFont(ofSize: 14, weight: .semibold)
    let textColor = UIColor(red: 28.0 / 255.0, green: 28.0 / 255.0, blue: 29.0 / 255.0, alpha: 1)
    let borderColor = UIColor(red: 210.0 / 255.0, green: 210.0 / 255.0, blue: 212.0 / 255.0, alpha: 1)

    let measured = (trimmedName as NSString).size(withAttributes: [.font: font])
    let textWidth = ceil(measured.width) + 2
    let textHeight = ceil(font.lineHeight)
    let pillWidth = textWidth + (horizontalPadding * 2)
    let pillHeight = textHeight + (verticalPadding * 2)
    let sideSpace = gap + pillWidth
    let canvasSize = CGSize(
      width: sideSpace + avatarSide + sideSpace,
      height: max(avatarSide, pillHeight)
    )
    let avatarX = sideSpace

    let format = UIGraphicsImageRendererFormat()
    format.opaque = false
    format.scale = UIScreen.main.scale
    let renderer = UIGraphicsImageRenderer(size: canvasSize, format: format)
    return renderer.image { _ in
      let avatarRect = CGRect(
        x: avatarX,
        y: (canvasSize.height - avatarSide) / 2,
        width: avatarSide,
        height: avatarSide
      )
      roundedAvatar.draw(in: avatarRect)

      let pillX = nameOnRight ? avatarX + avatarSide + gap : avatarX - gap - pillWidth
      let pillRect = CGRect(
        x: pillX,
        y: (canvasSize.height - avatarSide) / 2,
        width: pillWidth,
        height: pillHeight
      ).insetBy(dx: 0.5, dy: 0.5)
      let pillPath = UIBezierPath(roundedRect: pillRect, cornerRadius: pillRect.height / 2)
      UIColor.white.setFill()
      pillPath.fill()
      borderColor.setStroke()
      pillPath.lineWidth = 1
      pillPath.stroke()

      let paragraph = NSMutableParagraphStyle()
      paragraph.alignment = .center
      paragraph.lineBreakMode = .byClipping
      let textRect = CGRect(
        x: pillRect.minX + horizontalPadding,
        y: pillRect.minY + (pillRect.height - textHeight) / 2,
        width: pillRect.width - (horizontalPadding * 2),
        height: textHeight
      )
      (trimmedName as NSString).draw(
        in: textRect,
        withAttributes: [
          .font: font,
          .foregroundColor: textColor,
          .paragraphStyle: paragraph
        ]
      )
    }
  }

  private func limitedUserName(_ userName: String) -> String {
    let name = userName.trimmingCharacters(in: .whitespacesAndNewlines)
    let maxCharacters = 20
    guard name.count > maxCharacters else { return name }
    let end = name.index(name.startIndex, offsetBy: maxCharacters - 1)
    return String(name[..<end]) + "…"
  }

  private func placeholderAvatar(side: CGFloat) -> UIImage {
    let format = UIGraphicsImageRendererFormat()
    format.opaque = false
    format.scale = UIScreen.main.scale
    let renderer = UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format)
    return renderer.image { _ in
      let rect = CGRect(x: 0.5, y: 0.5, width: side - 1, height: side - 1)
      let path = UIBezierPath(ovalIn: rect)
      UIColor(white: 0.9, alpha: 1).setFill()
      path.fill()
      UIColor.white.setStroke()
      path.lineWidth = 1
      path.stroke()
    }
  }

  func downloadImageToTemp(urlString: String, userId: String , completion: @escaping (Result<(UIImage,URL), Error>) -> Void) {
    let tempDir = FileManager.default.temporaryDirectory
    let fileURL = tempDir.appendingPathComponent("\(userId).jpg")
    if FileManager.default.fileExists(atPath: fileURL.path) {
      completion(.success((UIImage(contentsOfFile: fileURL.path)!, fileURL)))
      return
    }

    guard let url = URL(string: urlString) else {
      completion(.failure(NSError(domain: "InvalidURL", code: -1)))
      return
    }

    let task = URLSession.shared.dataTask(with: url) {[userId] data, response, error in
      if let error = error {
        completion(.failure(error))
        return
      }

      guard let data = data,
              let image = UIImage(data: data)?.withRounded(radius: 10, borderWidth: 1, borderColor: UIColor.white),
              let newImageData = image.pngData()
      else {
        completion(.failure(NSError(domain: "InvalidImageData", code: -2)))
        return
      }

      // Create a temp file URL
      let tempDir = FileManager.default.temporaryDirectory
      let fileURL = tempDir.appendingPathComponent("\(userId).jpg")

      do {
        try newImageData.write(to: fileURL)
        completion(.success((image,fileURL)))
      } catch {
        completion(.failure(error))
      }
    }
    task.resume()
  }
}

private final class WaypointCalloutView: UIView {
  private let label = UILabel()
  private let tailHeight: CGFloat = 8

  init(text: String) {
    super.init(frame: .zero)
    isOpaque = false
    backgroundColor = .clear
    label.text = text
    label.font = .systemFont(ofSize: 14, weight: .semibold)
    label.textColor = UIColor(red: 28.0 / 255.0, green: 28.0 / 255.0, blue: 29.0 / 255.0, alpha: 1)
    label.numberOfLines = 4
    label.textAlignment = .center
    addSubview(label)

    let horizontalPadding: CGFloat = 12
    let verticalPadding: CGFloat = 8
    let maxWidth: CGFloat = 220
    let textSize = label.sizeThatFits(CGSize(width: maxWidth - horizontalPadding * 2, height: 160))
    let width = min(maxWidth, max(ceil(textSize.width) + horizontalPadding * 2, 72))
    let height = ceil(textSize.height) + verticalPadding * 2 + tailHeight
    bounds = CGRect(x: 0, y: 0, width: width, height: height)
    label.frame = CGRect(
      x: horizontalPadding,
      y: verticalPadding,
      width: width - horizontalPadding * 2,
      height: ceil(textSize.height)
    )
  }

  required init?(coder: NSCoder) {
    fatalError("init(coder:) has not been implemented")
  }

  override func draw(_ rect: CGRect) {
    let body = CGRect(x: 1, y: 1, width: rect.width - 2, height: rect.height - tailHeight - 1)
    let path = UIBezierPath(roundedRect: body, cornerRadius: min(18, body.height / 2))
    let midX = rect.midX
    path.move(to: CGPoint(x: midX - 7, y: body.maxY - 0.5))
    path.addLine(to: CGPoint(x: midX, y: rect.maxY - 1))
    path.addLine(to: CGPoint(x: midX + 7, y: body.maxY - 0.5))
    path.close()
    layer.shadowColor = UIColor.black.cgColor
    layer.shadowOpacity = 0.18
    layer.shadowRadius = 3
    layer.shadowOffset = CGSize(width: 0, height: 1)
    layer.shadowPath = path.cgPath
    UIColor.white.setFill()
    path.fill()
  }
}
