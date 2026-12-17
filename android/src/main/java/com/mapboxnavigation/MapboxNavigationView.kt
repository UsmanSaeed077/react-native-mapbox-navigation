package com.mapboxnavigation

import LRUCache
import android.animation.TypeEvaluator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.Log
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import kotlin.math.ceil
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.UiThreadUtil.runOnUiThread
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.events.RCTEventEmitter
import androidx.appcompat.content.res.AppCompatResources
import com.mapbox.api.directions.v5.DirectionsCriteria
import com.mapbox.api.directions.v5.MapboxDirections
import com.mapbox.api.directions.v5.models.DirectionsResponse
import com.mapbox.api.directions.v5.models.RouteOptions
import com.mapbox.bindgen.Expected
import com.google.gson.JsonObject
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.ResourceOptionsManager
import com.mapbox.maps.ViewAnnotationAnchor
import com.mapbox.maps.ViewAnnotationOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.layers.properties.generated.IconPitchAlignment
import com.mapbox.maps.plugin.LocationPuck2D
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.annotation.AnnotationConfig
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.addLayerBelow
import com.mapbox.maps.extension.style.layers.generated.LineLayer
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.properties.generated.LineCap
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import com.mapbox.maps.extension.observable.eventdata.CameraChangedEventData
import com.mapbox.maps.extension.observable.eventdata.MapLoadingErrorEventData
import com.mapbox.maps.extension.observable.model.MapLoadErrorType
import com.mapbox.maps.plugin.delegates.listeners.OnCameraChangeListener
import com.mapbox.maps.plugin.delegates.listeners.OnMapLoadErrorListener
import com.mapbox.maps.plugin.gestures.OnMapClickListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.locationcomponent.LocationComponentConstants
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.navigation.base.ExperimentalPreviewMapboxNavigationAPI
import com.mapbox.navigation.base.TimeFormat
import com.mapbox.navigation.base.extensions.applyDefaultNavigationOptions
import com.mapbox.navigation.base.extensions.applyLanguageAndVoiceUnitOptions
import com.mapbox.navigation.base.formatter.DistanceFormatterOptions
import com.mapbox.navigation.base.formatter.UnitType
import com.mapbox.navigation.base.options.NavigationOptions
import com.mapbox.navigation.base.route.NavigationRoute
import com.mapbox.navigation.base.route.NavigationRouterCallback
import com.mapbox.navigation.base.route.RouterFailure
import com.mapbox.navigation.base.route.RouterOrigin
import com.mapbox.navigation.base.trip.model.RouteLegProgress
import com.mapbox.navigation.base.trip.model.RouteProgress
import com.mapbox.navigation.core.MapboxNavigation
import com.mapbox.navigation.core.MapboxNavigationProvider
import com.mapbox.navigation.core.replay.route.ReplayRouteMapper
import com.mapbox.navigation.core.arrival.ArrivalObserver
import com.mapbox.navigation.core.directions.session.RoutesObserver
import com.mapbox.navigation.core.routealternatives.NavigationRouteAlternativesObserver
import com.mapbox.navigation.core.routealternatives.RouteAlternativesError
import com.mapbox.navigation.core.formatter.MapboxDistanceFormatter
import com.mapbox.navigation.core.trip.session.LocationMatcherResult
import com.mapbox.navigation.core.trip.session.LocationObserver
import com.mapbox.navigation.core.trip.session.RouteProgressObserver
import com.mapbox.navigation.core.trip.session.VoiceInstructionsObserver
import com.mapbox.navigation.ui.base.util.MapboxNavigationConsumer
import com.mapbox.navigation.ui.maneuver.api.MapboxManeuverApi
import com.mapbox.navigation.ui.maneuver.model.ManeuverPrimaryOptions
import com.mapbox.navigation.ui.maneuver.model.ManeuverSecondaryOptions
import com.mapbox.navigation.ui.maneuver.model.ManeuverSubOptions
import com.mapbox.navigation.ui.maneuver.model.ManeuverViewOptions
import com.mapbox.navigation.ui.maneuver.view.MapboxManeuverView
import com.mapbox.navigation.ui.tripprogress.api.MapboxTripProgressApi
import com.mapbox.navigation.ui.tripprogress.model.DistanceRemainingFormatter
import com.mapbox.navigation.ui.tripprogress.model.EstimatedTimeToArrivalFormatter
import com.mapbox.navigation.ui.tripprogress.model.PercentDistanceTraveledFormatter
import com.mapbox.navigation.ui.tripprogress.model.TimeRemainingFormatter
import com.mapbox.navigation.ui.tripprogress.model.TripProgressUpdateFormatter
import com.mapbox.navigation.ui.tripprogress.view.MapboxTripProgressView
import com.mapbox.navigation.ui.maps.NavigationStyles
import com.mapbox.navigation.ui.maps.camera.NavigationCamera
import com.mapbox.navigation.ui.maps.camera.data.MapboxNavigationViewportDataSource
import com.mapbox.navigation.ui.maps.camera.lifecycle.NavigationBasicGesturesHandler
import com.mapbox.navigation.ui.maps.camera.state.NavigationCameraState
import com.mapbox.navigation.ui.maps.camera.transition.NavigationCameraTransitionOptions
import com.mapbox.navigation.ui.maps.location.NavigationLocationProvider
import com.mapbox.navigation.ui.maps.route.RouteLayerConstants.TOP_LEVEL_ROUTE_LINE_LAYER_ID
import com.mapbox.navigation.ui.maps.route.arrow.api.MapboxRouteArrowApi
import com.mapbox.navigation.ui.maps.route.arrow.api.MapboxRouteArrowView
import com.mapbox.navigation.ui.maps.route.arrow.model.RouteArrowOptions
import com.mapbox.navigation.ui.maps.route.line.api.MapboxRouteLineApi
import com.mapbox.navigation.ui.maps.route.line.api.MapboxRouteLineView
import com.mapbox.navigation.ui.maps.route.line.model.MapboxRouteLineOptions
import com.mapbox.navigation.ui.voice.api.MapboxSpeechApi
import com.mapbox.navigation.ui.voice.api.MapboxVoiceInstructionsPlayer
import com.mapbox.navigation.ui.voice.model.SpeechAnnouncement
import com.mapbox.navigation.ui.voice.model.SpeechError
import com.mapbox.navigation.ui.voice.model.SpeechValue
import com.mapbox.navigation.ui.voice.model.SpeechVolume
import com.mapboxnavigation.databinding.NavigationViewBinding
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread
import android.graphics.*

@SuppressLint("ViewConstructor")
class MapboxNavigationView(private val context: ThemedReactContext) :
  FrameLayout(context.baseContext), ParticipantsManager.ParticipantsDelegate {
  private companion object {
    private const val BUTTON_ANIMATION_DURATION = 1500L
    private const val ROUTE_SOURCE_ID = "custom-directions-source"
    private const val ROUTE_LAYER_ID = "custom-directions-layer"
    private const val ROUTE_CASING_LAYER_ID = "custom-directions-casing-layer"
    private const val CONNECTOR_SOURCE_ID = "user-to-origin-source"
    private const val CONNECTOR_LAYER_ID = "user-to-origin-layer"
    private const val CONNECTOR_CASING_LAYER_ID = "user-to-origin-casing-layer"
    private const val ALTERNATIVE_SOURCE_ID = "alternative-route-source"
    private const val ALTERNATIVE_LAYER_ID = "alternative-route-layer"
    private const val ALTERNATIVE_CASING_LAYER_ID = "alternative-route-casing-layer"
    private const val ALTERNATIVE_COLOR = "#90CAF9"
    private const val ALTERNATIVE_CASING_COLOR = "#64B5F6"
    private const val CONNECTOR_COLOR = "#F57C00"
    private const val DRIVE_LINE_COLOR = "#1E88E5"
    private const val ROUTE_CASING_COLOR = "#2F7AC6"
    private const val ROUTE_MARKER_LAYER_ID = "route-marker-layer"
    private const val ORIGIN_ARRIVAL_METERS = 50f
    private const val FINAL_ARRIVAL_METERS = 50.0
    /** Share of the route the puck must drive before a nearby destination can finish the trip. */
    private const val MIN_ROUTE_COVERED = 0.85
    /** A single progress jump this large, before the route is underway, is a round-trip snap. */
    private const val ARRIVAL_PROGRESS_JUMP = 0.5
    private const val ARRIVAL_MIN_STEP_METERS = 2.0
    private const val ARRIVAL_MAX_STEP_METERS = 1500.0
    private const val AVATAR_SIZE = 180
    private const val MAX_USERNAME_CHARS = 20
    private const val USERNAME_TEXT_SIZE = 40f
  }

  private var origin: Point? = null
  private var destination: Point? = null
  private var destinationTitle: String = "Destination"
  private var waypoints: List<Point> = listOf()
  private var waypointLegs: List<WaypointLegs> = listOf()
  private var distanceUnit: String = DirectionsCriteria.IMPERIAL
  private var locale = Locale.getDefault()
  private var travelMode: String = DirectionsCriteria.PROFILE_DRIVING
  private var customizedRoute: Boolean = false
  private var showContinuousAlternatives: Boolean = true
  private var showBottomBanner: Boolean = true
  private var showMapboxLogo: Boolean = true
  private var showAttributionButton: Boolean = true
  private var showUserName: Boolean = false
  private var navigationStopped: Boolean = false
  private var observersRegistered: Boolean = false
  private var alternativesObserverRegistered: Boolean = false
  private var drawnAlternativeIds: List<String> = emptyList()
  private var connectorDirections: MapboxDirections? = null
  private var shouldSimulateRoute: Boolean = false
  private var directionsResponse: String? = null
  private var navigationStartRequested = false
  private var primaryNavigationRoute: NavigationRoute? = null
  private var savedDriveRoute: NavigationRoute? = null
  private var savedDriveGeometry: String? = null
  private var savedDrivePrecision: Int = 6
  private var guidingOnConnector = false
  private var awaitingConnectorDecision = false
  private var savedDriveActive = false
  private var tripSessionStarted = false
  private var followCustomDrive = false
  private var routeLineLayersReady = false
  private var mapStyleLoadStarted = false
  private var mapStyleAttempts = 0
  private var mapStyleFailureNotified = false
  private var startupCameraApplied = false
  private var routeDelayNotified = false
  private var directionsWaitNotified = false
  private val userAnnotations: MutableMap<String, PointAnnotation> = mutableMapOf()
  private val animators: MutableMap<String, ValueAnimator> = mutableMapOf()
  private var latestParticipants: List<Map<String, Any>> = emptyList()
  private val markerImageKeys = mutableMapOf<String, String>()
  private val usernameOnRightById = mutableMapOf<String, Boolean>()
  private var observingCameraLayout = false
  private val cameraLayoutListener =
    object : OnCameraChangeListener {
      override fun onCameraChanged(eventData: CameraChangedEventData) {
        scheduleMarkerLayoutRefresh()
      }
    }
  private var markerLayoutRefreshScheduled = false
  private var refreshingMarkersForCamera = false
  private var cameraIsFollowing = true
  private var userPausedFollow = false
  private var lastJsLocationAtMs = 0L
  private var lastJsLatitude = Double.NaN
  private var lastJsLongitude = Double.NaN
  private var lastJsProgressAtMs = 0L
  private var activeRouteMeters = 0.0
  private var arrivalTraveledMeters = 0.0
  private var arrivalLastLat = Double.NaN
  private var arrivalLastLng = Double.NaN
  private var arrivalAnchorLat = Double.NaN
  private var arrivalAnchorLng = Double.NaN
  private var arrivalLastBearing = Double.NaN
  private var gradualFraction = 0.0
  private var routeDistanceTraveled = 0.0
  private var latestDistanceRemaining = Double.NaN
  private var lastFractionSample = -1.0
  private var progressSnappedAtStart = false
  private var finalLegIndex = 0
  private var finalArrivalEmitted = false
  private val autoResumeRunnable = Runnable {
    if (!cameraIsFollowing && userPausedFollow) {
      navigationCamera.requestNavigationCameraToFollowing()
    }
  }
  private val markerLayoutRefresh = Runnable {
    markerLayoutRefreshScheduled = false
    if (latestParticipants.isEmpty() || !showUserName) return@Runnable
    refreshingMarkersForCamera = true
    try {
      participantsDidUpdate(latestParticipants)
    } finally {
      refreshingMarkersForCamera = false
    }
  }
  public var pointAnnotationManager: PointAnnotationManager? = null
  private var routeAnnotationManager: PointAnnotationManager? = null
  private val routeMarkerAnnotations = mutableListOf<PointAnnotation>()
  private var waypointCallout: View? = null
  private var waypointCalloutShownAt = 0L
  private val waypointNumberBitmaps = mutableMapOf<Int, Bitmap>()
  private var destinationPinBitmap: Bitmap? = null
  val cacheManager = LRUCache<String, Uri>(10000000)

  /** Bindings to the example layout. */
  private var binding: NavigationViewBinding =
    NavigationViewBinding.inflate(LayoutInflater.from(context), this, true)

  /**
   * Produces the camera frames based on the location and routing data for the [navigationCamera] to
   * execute.
   */
  private var viewportDataSource = MapboxNavigationViewportDataSource(binding.mapView.getMapboxMap())

  /**
   * Used to execute camera transitions based on the data generated by the [viewportDataSource].
   * This includes transitions from route overview to route following and continuously updating the
   * camera as the location changes.
   */
  private var navigationCamera =
    NavigationCamera(binding.mapView.getMapboxMap(), binding.mapView.camera, viewportDataSource)

  /**
   * Mapbox Navigation entry point. There should only be one instance of this object for the app.
   * You can use [MapboxNavigationProvider] to help create and obtain that instance.
   */
  private var mapboxNavigation: MapboxNavigation? = null

  /*
   * Below are generated camera padding values to ensure that the route fits well on screen while
   * other elements are overlaid on top of the map (including instruction view, buttons, etc.)
   */
  private val pixelDensity = Resources.getSystem().displayMetrics.density
  private val overviewPadding: EdgeInsets by lazy {
    EdgeInsets(140.0 * pixelDensity, 40.0 * pixelDensity, 120.0 * pixelDensity, 40.0 * pixelDensity)
  }
  private val landscapeOverviewPadding: EdgeInsets by lazy {
    EdgeInsets(30.0 * pixelDensity, 380.0 * pixelDensity, 110.0 * pixelDensity, 20.0 * pixelDensity)
  }
  private val followingPadding: EdgeInsets by lazy {
    EdgeInsets(180.0 * pixelDensity, 40.0 * pixelDensity, 150.0 * pixelDensity, 40.0 * pixelDensity)
  }
  private val landscapeFollowingPadding: EdgeInsets by lazy {
    EdgeInsets(30.0 * pixelDensity, 380.0 * pixelDensity, 110.0 * pixelDensity, 40.0 * pixelDensity)
  }

  /**
   * Generates updates for the [MapboxManeuverView] to display the upcoming maneuver instructions
   * and remaining distance to the maneuver point.
   */
  private lateinit var maneuverApi: MapboxManeuverApi

  /**
   * Generates updates for the [MapboxTripProgressView] that include remaining time and distance to
   * the destination.
   */
  private lateinit var tripProgressApi: MapboxTripProgressApi

  /**
   * Stores and updates the state of whether the voice instructions should be played as they come or
   * muted.
   */
  private var isVoiceInstructionsMuted = false
    set(value) {
      field = value
      if (value) {
        binding.soundButton.muteAndExtend(BUTTON_ANIMATION_DURATION)
        voiceInstructionsPlayer?.volume(SpeechVolume(0f))
      } else {
        binding.soundButton.unmuteAndExtend(BUTTON_ANIMATION_DURATION)
        voiceInstructionsPlayer?.volume(SpeechVolume(1f))
      }
    }

  /**
   * Extracts message that should be communicated to the driver about the upcoming maneuver. When
   * possible, downloads a synthesized audio file that can be played back to the driver.
   */
  private lateinit var speechApi: MapboxSpeechApi

  /**
   * Plays the synthesized audio files with upcoming maneuver instructions or uses an on-device
   * Text-To-Speech engine to communicate the message to the driver. NOTE: do not use lazy
   * initialization for this class since it takes some time to initialize the system services
   * required for on-device speech synthesis. With lazy initialization there is a high risk that
   * said services will not be available when the first instruction has to be played.
   * [MapboxVoiceInstructionsPlayer] should be instantiated in `Activity#onCreate`.
   */
  private var voiceInstructionsPlayer: MapboxVoiceInstructionsPlayer? = null

  /** Observes when a new voice instruction should be played. */
  private val voiceInstructionsObserver = VoiceInstructionsObserver { voiceInstructions ->
    speechApi.generate(voiceInstructions, speechCallback)
  }

  /**
   * Based on whether the synthesized audio file is available, the callback plays the file or uses
   * the fall back which is played back using the on-device Text-To-Speech engine.
   */
  private val speechCallback =
    MapboxNavigationConsumer<Expected<SpeechError, SpeechValue>> { expected ->
      expected.fold(
        { error ->
          // play the instruction via fallback text-to-speech engine
          voiceInstructionsPlayer?.play(error.fallback, voiceInstructionsPlayerCallback)
        },
        { value ->
          // play the sound file from the external generator
          voiceInstructionsPlayer?.play(
            value.announcement,
            voiceInstructionsPlayerCallback
          )
        }
      )
    }

  /**
   * When a synthesized audio file was downloaded, this callback cleans up the disk after it was
   * played.
   */
  private val voiceInstructionsPlayerCallback =
    MapboxNavigationConsumer<SpeechAnnouncement> { value ->
      // remove already consumed file to free-up space
      speechApi.clean(value)
    }

  /**
   * [NavigationLocationProvider] is a utility class that helps to provide location updates
   * generated by the Navigation SDK to the Maps SDK in order to update the user location indicator
   * on the map.
   */
  private val navigationLocationProvider = NavigationLocationProvider()

  /**
   * Route line layers sit below road labels. Colors use the Navigation SDK defaults.
   */
  private val routeLineOptions: MapboxRouteLineOptions by lazy {
    MapboxRouteLineOptions.Builder(context)
      .withRouteLineBelowLayerId("road-label-navigation")
      .build()
  }

  /**
   * RouteLine: This class is responsible for rendering route line related mutations generated by
   * the [routeLineApi]
   */
  private val routeLineView by lazy { MapboxRouteLineView(routeLineOptions) }

  /**
   * RouteLine: This class is responsible for generating route line related data which must be
   * rendered by the [routeLineView] in order to visualize the route line on the map.
   */
  private val routeLineApi: MapboxRouteLineApi by lazy { MapboxRouteLineApi(routeLineOptions) }

  /**
   * RouteArrow: This class is responsible for generating data related to maneuver arrows. The data
   * generated must be rendered by the [routeArrowView] in order to apply mutations to the map.
   */
  private val routeArrowApi: MapboxRouteArrowApi by lazy { MapboxRouteArrowApi() }

  /**
   * RouteArrow: Customization of the maneuver arrow(s) can be done using the [RouteArrowOptions].
   * Here the above layer ID is used to determine where in the map layer stack the arrows appear.
   * Above the layer of the route traffic line is being used here. Your use case may necessitate
   * adjusting this to a different layer position.
   */
  private val routeArrowOptions by lazy {
    RouteArrowOptions.Builder(context).withAboveLayerId(TOP_LEVEL_ROUTE_LINE_LAYER_ID).build()
  }

  /**
   * RouteArrow: This class is responsible for rendering the arrow related mutations generated by
   * the [routeArrowApi]
   */
  private val routeArrowView: MapboxRouteArrowView by lazy {
    MapboxRouteArrowView(routeArrowOptions)
  }

  /**
   * Gets notified with location updates.
   *
   * Exposes raw updates coming directly from the location services and the updates enhanced by the
   * Navigation SDK (cleaned up and matched to the road).
   */
  private val locationObserver =
    object : LocationObserver {
      var firstLocationUpdateReceived = false

      override fun onNewRawLocation(rawLocation: Location) {
        // not handled
      }

      override fun onNewLocationMatcherResult(locationMatcherResult: LocationMatcherResult) {
        val enhancedLocation = locationMatcherResult.enhancedLocation
        // update location puck's position on the map
        navigationLocationProvider.changePosition(
          location = enhancedLocation,
          keyPoints = locationMatcherResult.keyPoints,
        )
        recordArrivalMovement(enhancedLocation.latitude, enhancedLocation.longitude)
        maybeEmitRouteCompletion(enhancedLocation.latitude, enhancedLocation.longitude)

        if (awaitingConnectorDecision) {
          awaitingConnectorDecision = false
          removeCallbacks(gpsWatchdog)
          decideConnectorFrom(
            Point.fromLngLat(enhancedLocation.longitude, enhancedLocation.latitude)
          )
        } else if (
          guidingOnConnector &&
            distanceToOriginMeters(enhancedLocation.latitude, enhancedLocation.longitude) <=
            ORIGIN_ARRIVAL_METERS
        ) {
          startSavedDrive(followUser = true)
        }

        // update camera position to account for new location
        viewportDataSource.onLocationChanged(enhancedLocation)
        viewportDataSource.evaluate()

        // A customized route can be far from the device. Keep the camera on that
        // route instead of framing the live GPS fix.
        ensureRouteLineBelowPuck()

        if (!firstLocationUpdateReceived) {
          firstLocationUpdateReceived = true
          // A customized route stays framed on its own camera until guidance is
          // actually following the driver. Standard guidance follows immediately.
          if (shouldFollowNavigationCamera()) {
            userPausedFollow = false
            cancelAutoResume()
            navigationCamera.requestNavigationCameraToFollowing(
              stateTransitionOptions =
                NavigationCameraTransitionOptions.Builder()
                  .maxDuration(0)
                  .build()
            )
          }
        }

        val event = Arguments.createMap()
        event.putDouble("longitude", enhancedLocation.longitude)
        event.putDouble("latitude", enhancedLocation.latitude)
        event.putDouble(
          "heading",
          if (enhancedLocation.hasBearing()) enhancedLocation.bearing.toDouble() else 0.0
        )
        event.putDouble(
          "accuracy",
          if (enhancedLocation.hasAccuracy()) enhancedLocation.accuracy.toDouble() else 0.0
        )
        val now = SystemClock.elapsedRealtime()
        val movedEnough =
          lastJsLatitude.isNaN() ||
            distanceMeters(
              lastJsLatitude,
              lastJsLongitude,
              enhancedLocation.latitude,
              enhancedLocation.longitude
            ) >= 25.0
        if (movedEnough && now - lastJsLocationAtMs >= 10_000L) {
          lastJsLocationAtMs = now
          lastJsLatitude = enhancedLocation.latitude
          lastJsLongitude = enhancedLocation.longitude
          context.getJSModule(RCTEventEmitter::class.java)
            .receiveEvent(id, "onLocationChange", event)
        }
      }
    }

  /** Gets notified with progress along the currently active route. */
  private val routeProgressObserver = RouteProgressObserver { routeProgress ->
    noteRouteProgress(routeProgress)
    maybeEmitRouteCompletion(arrivalLastLat, arrivalLastLng)
    // update the camera position to account for the progressed fragment of the route
    if (routeProgress.fractionTraveled.toDouble() != 0.0) {
      viewportDataSource.onRouteProgressChanged(routeProgress)
    }
    viewportDataSource.evaluate()

    // draw the upcoming maneuver arrow on the map
    val style = binding.mapView.getMapboxMap().getStyle()
    if (style != null) {
      val maneuverArrowResult = routeArrowApi.addUpcomingManeuverArrow(routeProgress)
      routeArrowView.renderManeuverUpdate(style, maneuverArrowResult)
    }

    // update top banner with maneuver instructions
    if (::maneuverApi.isInitialized && ::tripProgressApi.isInitialized) {
      val maneuvers = maneuverApi.getManeuvers(routeProgress)
      maneuvers.fold(
        { error -> Log.w("Maneuvers error:", error.throwable) },
        {
          val maneuverViewOptions =
            ManeuverViewOptions.Builder()
              .primaryManeuverOptions(
                ManeuverPrimaryOptions.Builder()
                  .textAppearance(R.style.PrimaryManeuverTextAppearance)
                  .build()
              )
              .secondaryManeuverOptions(
                ManeuverSecondaryOptions.Builder()
                  .textAppearance(R.style.ManeuverTextAppearance)
                  .build()
              )
              .subManeuverOptions(
                ManeuverSubOptions.Builder()
                  .textAppearance(R.style.ManeuverTextAppearance)
                  .build()
              )
              .stepDistanceTextAppearance(R.style.StepDistanceRemainingAppearance)
              .build()

          binding.maneuverView.visibility = View.VISIBLE
          binding.maneuverView.updateManeuverViewOptions(maneuverViewOptions)
          binding.maneuverView.renderManeuvers(maneuvers)
        }
      )

      binding.tripProgressView.render(tripProgressApi.getTripProgress(routeProgress))
    }

    val now = SystemClock.elapsedRealtime()
    if (now - lastJsProgressAtMs >= 8_000L) {
      lastJsProgressAtMs = now
      val event = Arguments.createMap()
      event.putDouble("distanceTraveled", routeProgress.distanceTraveled.toDouble())
      event.putDouble("durationRemaining", routeProgress.durationRemaining)
      event.putDouble("fractionTraveled", routeProgress.fractionTraveled.toDouble())
      event.putDouble("distanceRemaining", routeProgress.distanceRemaining.toDouble())
      context.getJSModule(RCTEventEmitter::class.java)
        .receiveEvent(id, "onRouteProgressChange", event)
    }
  }

  /**
   * Gets notified whenever the tracked routes change.
   *
   * A change can mean:
   * - routes get changed with [MapboxNavigation.setNavigationRoutes]
   * - routes annotations get refreshed (for example, congestion annotation that indicate the live
   * traffic along the route)
   * - driver got off route and a reroute was executed
   */
  private val routesObserver = RoutesObserver { routeUpdateResult ->
    if (routeUpdateResult.navigationRoutes.isNotEmpty()) {
      primaryNavigationRoute = routeUpdateResult.navigationRoutes.first()
      // The Navigation route-line view moves layers through native code and that
      // call kills the process. Draw the route geometry directly instead.
      drawPrimaryRouteLine()
      drawAlternativeRouteLines(routeUpdateResult.navigationRoutes)

      // Update the viewport before framing so overview uses the full route.
      viewportDataSource.onRouteChanged(routeUpdateResult.navigationRoutes.first())
      viewportDataSource.evaluate()
      frameRouteCamera()
    } else {
      primaryNavigationRoute = null
      drawnAlternativeIds = emptyList()
      clearPrimaryRouteLine()
      clearAlternativeRouteLines()
      val style = binding.mapView.getMapboxMap().getStyle()
      if (style != null) {
        routeArrowView.render(style, routeArrowApi.clearArrows())
      }

      // remove the route reference from camera position evaluations
      viewportDataSource.clearRouteData()
      viewportDataSource.evaluate()
    }
  }

  private val alternativesObserver =
    object : NavigationRouteAlternativesObserver {
      override fun onRouteAlternatives(
        routeProgress: RouteProgress,
        alternatives: List<NavigationRoute>,
        routerOrigin: RouterOrigin
      ) {
        if (navigationStopped || customizedRoute || !showContinuousAlternatives) {
          return
        }
        val primary = primaryNavigationRoute ?: return
        val ids = alternatives.map { it.id }
        if (ids == drawnAlternativeIds) {
          return
        }
        drawnAlternativeIds = ids
        mapboxNavigation?.setNavigationRoutes(listOf(primary) + alternatives)
      }

      override fun onRouteAlternativesError(error: RouteAlternativesError) {
        Log.w("MapboxNavigation", "Alternative routes: $error")
      }
    }

  init {
    onCreate()
  }

  private fun buildNavigationOptions(): NavigationOptions {
    val builder = NavigationOptions.Builder(context)
    val tokenResId = context.resources.getIdentifier(
      "mapbox_access_token",
      "string",
      context.packageName
    )
    if (tokenResId != 0) {
      val token = context.getString(tokenResId)
      if (token.isNotBlank()) {
        builder.accessToken(token)
      }
    }
    return builder.build()
  }

  private fun onCreate() {
    // initialize Mapbox Navigation
    mapboxNavigation =
      if (MapboxNavigationProvider.isCreated()) {
        MapboxNavigationProvider.retrieve()
      } else {
        MapboxNavigationProvider.create(buildNavigationOptions())
      }
    ParticipantsManager.shared?.delegate = this
    setBackgroundColor(Color.parseColor("#EDE8DB"))
    applyMapOrnaments()
    ensureMapStyle()
  }

  @SuppressLint("MissingPermission")
  private fun initNavigation() {
    if (navigationStopped) {
      return
    }
    if (origin == null || destination == null) {
      navigationStartRequested = false
      reportStartupProblem("Origin and destination are required.")
      return
    }

    // The style is already loading from onCreate. Frame the origin only after it
    // is applied so the style load cannot reset the camera back to the globe.
    frameStartupCamera()

    // Start Navigation
    startNavigation()

    // set the animations lifecycle listener to ensure the NavigationCamera stops
    // automatically following the user location when the map is interacted with
    binding.mapView.camera.addCameraAnimationsLifecycleListener(
      NavigationBasicGesturesHandler(navigationCamera)
    )
    navigationCamera.registerNavigationCameraStateChangeObserver { navigationCameraState ->
      // shows/hide the recenter button depending on the camera state
      when (navigationCameraState) {
        NavigationCameraState.TRANSITION_TO_FOLLOWING, NavigationCameraState.FOLLOWING -> {
          binding.recenter.visibility = View.INVISIBLE
          cameraIsFollowing = true
          userPausedFollow = false
          cancelAutoResume()
        }

        NavigationCameraState.TRANSITION_TO_OVERVIEW,
        NavigationCameraState.OVERVIEW,
        NavigationCameraState.IDLE -> {
          binding.recenter.visibility = View.VISIBLE
          cameraIsFollowing = false
          if (userPausedFollow) {
            scheduleAutoResume()
          }
        }
      }
    }
    binding.mapView.setOnTouchListener { _, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN,
        MotionEvent.ACTION_POINTER_DOWN,
        MotionEvent.ACTION_MOVE,
        MotionEvent.ACTION_UP,
        MotionEvent.ACTION_POINTER_UP,
        MotionEvent.ACTION_CANCEL -> noteMapInteraction()
      }
      false
    }
    // set the padding values depending on screen orientation and visible view layout
    if (this.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
      viewportDataSource.overviewPadding = landscapeOverviewPadding
    } else {
      viewportDataSource.overviewPadding = overviewPadding
    }
    if (this.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
      viewportDataSource.followingPadding = landscapeFollowingPadding
    } else {
      viewportDataSource.followingPadding = followingPadding
    }

    // make sure to use the same DistanceFormatterOptions across different features
    val unitType = if (distanceUnit == "imperial") UnitType.IMPERIAL else UnitType.METRIC
    val distanceFormatterOptions =
      DistanceFormatterOptions.Builder(context).unitType(unitType).build()

    // initialize maneuver api that feeds the data to the top banner maneuver view
    maneuverApi = MapboxManeuverApi(MapboxDistanceFormatter(distanceFormatterOptions))

    // initialize bottom progress view
    tripProgressApi =
      MapboxTripProgressApi(
        TripProgressUpdateFormatter.Builder(context)
          .distanceRemainingFormatter(
            DistanceRemainingFormatter(distanceFormatterOptions)
          )
          .timeRemainingFormatter(TimeRemainingFormatter(context))
          .percentRouteTraveledFormatter(PercentDistanceTraveledFormatter())
          .estimatedTimeToArrivalFormatter(
            EstimatedTimeToArrivalFormatter(
              context,
              TimeFormat.NONE_SPECIFIED
            )
          )
          .build()
      )
    // initialize voice instructions api and the voice instruction player
    val accessToken = ResourceOptionsManager.getDefault(context).resourceOptions.accessToken
    speechApi = MapboxSpeechApi(context, accessToken, locale.language)
    voiceInstructionsPlayer = MapboxVoiceInstructionsPlayer(context, locale.language)

    // initialize view interactions
    binding.mapView.gestures.addOnMapClickListener(
      OnMapClickListener {
        dismissWaypointCalloutFromMapTap()
        false
      }
    )
    binding.stop.setOnClickListener {
      val event = Arguments.createMap()
      event.putString("message", "Navigation Cancel")
      context.getJSModule(RCTEventEmitter::class.java).receiveEvent(id, "onCancelNavigation", event)
    }

    binding.recenter.setOnClickListener {
      userPausedFollow = false
      cancelAutoResume()
      navigationCamera.requestNavigationCameraToFollowing()
      binding.routeOverview.showTextAndExtend(BUTTON_ANIMATION_DURATION)
    }
    binding.routeOverview.setOnClickListener {
      if (!showContinuousAlternatives) {
        return@setOnClickListener
      }
      userPausedFollow = true
      navigationCamera.requestNavigationCameraToOverview()
      binding.recenter.showTextAndExtend(BUTTON_ANIMATION_DURATION)
    }
    binding.soundButton.setOnClickListener {
      // mute/unmute voice instructions
      isVoiceInstructionsMuted = !isVoiceInstructionsMuted
    }

    // Check initial muted or not
    if (this.isVoiceInstructionsMuted) {
      binding.soundButton.mute()
      voiceInstructionsPlayer?.volume(SpeechVolume(0f))
    } else {
      binding.soundButton.unmute()
      voiceInstructionsPlayer?.volume(SpeechVolume(1f))
    }
  }

  /**
   * Ends guidance and location tracking for this view. A later mount creates a
   * new view and starts a new session on the shared MapboxNavigation instance.
   * Calling this again, including from unmount, does nothing.
   */
  @OptIn(ExperimentalPreviewMapboxNavigationAPI::class)
  fun stopNavigation() {
    if (navigationStopped) {
      return
    }
    navigationStopped = true
    connectorDirections?.cancelCall()
    connectorDirections = null
    connectorRequestPending = false
    awaitingConnectorDecision = false
    removeCallbacks(styleWatchdog)
    removeCallbacks(styleRetry)
    removeCallbacks(gpsWatchdog)
    removeCallbacks(routeWatchdog)
    removeCallbacks(markerLayoutRefresh)
    cancelAutoResume()
    unregisterNavigationObservers()
    if (::maneuverApi.isInitialized) {
      maneuverApi.cancel()
    }
    routeLineApi.cancel()
    routeLineView.cancel()
    if (::speechApi.isInitialized) {
      speechApi.cancel()
    }
    voiceInstructionsPlayer?.shutdown()
    voiceInstructionsPlayer = null
    if (observingCameraLayout) {
      binding.mapView.getMapboxMap().removeOnCameraChangeListener(cameraLayoutListener)
      observingCameraLayout = false
    }
    val navigation = mapboxNavigation
    navigation?.mapboxReplayer?.stop()
    navigation?.mapboxReplayer?.finish()
    navigation?.setNavigationRoutes(emptyList())
    navigation?.stopTripSession()
    tripSessionStarted = false
    binding.mapView.location.enabled = false
    binding.soundButton.visibility = INVISIBLE
    binding.maneuverView.visibility = INVISIBLE
    binding.routeOverview.visibility = INVISIBLE
    binding.tripProgressCard.visibility = INVISIBLE
    binding.recenter.visibility = INVISIBLE
  }

  private fun unregisterNavigationObservers() {
    val navigation = mapboxNavigation ?: return
    if (observersRegistered) {
      navigation.unregisterRoutesObserver(routesObserver)
      navigation.unregisterArrivalObserver(arrivalObserver)
      navigation.unregisterLocationObserver(locationObserver)
      navigation.unregisterRouteProgressObserver(routeProgressObserver)
      navigation.unregisterVoiceInstructionsObserver(voiceInstructionsObserver)
      observersRegistered = false
    }
    if (alternativesObserverRegistered) {
      navigation.unregisterRouteAlternativesObserver(alternativesObserver)
      alternativesObserverRegistered = false
    }
  }

  private fun startNavigation() {
    // initialize location puck
    binding.mapView.location.apply {
      setLocationProvider(navigationLocationProvider)
      this.locationPuck =
        LocationPuck2D(
          bearingImage =
            AppCompatResources.getDrawable(
              context,
              com.mapbox.navigation.ui.maps.R.drawable.mapbox_navigation_puck_icon
            )
        )
      enabled = true
    }

    startRoute()
  }

  private val arrivalObserver =
    object : ArrivalObserver {

      override fun onWaypointArrival(routeProgress: RouteProgress) {
        // Intermediate stops stay inside the trip. onArrive means the route is finished.
      }

      override fun onNextRouteLegStart(routeLegProgress: RouteLegProgress) {
        // do something when the user starts a new leg
      }

      override fun onFinalDestinationArrival(routeProgress: RouteProgress) {
        if (guidingOnConnector) {
          startSavedDrive(followUser = true)
          return
        }
        noteRouteProgress(routeProgress)
        maybeEmitRouteCompletion(
          arrivalLastLat,
          arrivalLastLng,
          sdkReportsFinalArrival = true
        )
      }
    }

  /**
   * A round trip starts on the destination coordinate. Proximity alone would
   * finish the drive before the rest of the route is driven. Route progress
   * that advances in small steps is the distance traveled; a jump to the end
   * at the start is ignored.
   */
  private fun resetArrivalProgress(route: NavigationRoute) {
    activeRouteMeters = route.directionsRoute.distance()
    arrivalTraveledMeters = 0.0
    arrivalLastLat = Double.NaN
    arrivalLastLng = Double.NaN
    arrivalAnchorLat = Double.NaN
    arrivalAnchorLng = Double.NaN
    arrivalLastBearing = Double.NaN
    gradualFraction = 0.0
    routeDistanceTraveled = 0.0
    latestDistanceRemaining = Double.NaN
    lastFractionSample = -1.0
    progressSnappedAtStart = false
    finalLegIndex = (route.directionsRoute.legs()?.size ?: 1) - 1
    finalArrivalEmitted = false
  }

  private fun noteRouteProgress(routeProgress: RouteProgress) {
    if (guidingOnConnector || finalArrivalEmitted || activeRouteMeters <= 0.0) {
      return
    }
    val traveled = routeProgress.distanceTraveled.toDouble()
    val remaining = routeProgress.distanceRemaining.toDouble()
    val reportedTotal = traveled + remaining
    val tolerance = Math.max(30.0, activeRouteMeters * 0.25)
    if (Math.abs(reportedTotal - activeRouteMeters) > tolerance) {
      return
    }
    val fraction = routeProgress.fractionTraveled.toDouble().coerceIn(0.0, 1.0)
    if (lastFractionSample < 0.0) {
      lastFractionSample = fraction
      progressSnappedAtStart = fraction >= ARRIVAL_PROGRESS_JUMP
      if (!progressSnappedAtStart) {
        latestDistanceRemaining = remaining
        routeDistanceTraveled = traveled
      }
      return
    }
    val delta = fraction - lastFractionSample
    lastFractionSample = fraction
    if (progressSnappedAtStart) {
      return
    }
    if (delta >= ARRIVAL_PROGRESS_JUMP && gradualFraction < 0.5) {
      progressSnappedAtStart = true
      return
    }
    if (delta > 0.0 && delta < ARRIVAL_PROGRESS_JUMP) {
      gradualFraction += delta
    }
    if (traveled > routeDistanceTraveled) {
      routeDistanceTraveled = traveled
    }
    latestDistanceRemaining = remaining
  }

  private fun recordArrivalMovement(latitude: Double, longitude: Double) {
    arrivalLastLat = latitude
    arrivalLastLng = longitude
    if (guidingOnConnector) {
      return
    }
    if (arrivalAnchorLat.isNaN()) {
      arrivalAnchorLat = latitude
      arrivalAnchorLng = longitude
      return
    }
    val step = distanceMeters(arrivalAnchorLat, arrivalAnchorLng, latitude, longitude)
    if (step < ARRIVAL_MIN_STEP_METERS) {
      return
    }
    val bearing = bearingDegrees(arrivalAnchorLat, arrivalAnchorLng, latitude, longitude)
    if (!arrivalLastBearing.isNaN()) {
      var turn = Math.abs(bearing - arrivalLastBearing)
      if (turn > 180.0) {
        turn = 360.0 - turn
      }
      // A short reversal is GPS jitter, not progress along the route.
      if (turn > 100.0 && step < 30.0) {
        arrivalLastBearing = bearing
        arrivalAnchorLat = latitude
        arrivalAnchorLng = longitude
        return
      }
    }
    if (step <= ARRIVAL_MAX_STEP_METERS) {
      arrivalTraveledMeters += step
    }
    arrivalLastBearing = bearing
    arrivalAnchorLat = latitude
    arrivalAnchorLng = longitude
  }

  private fun bearingDegrees(
    lat1: Double,
    lng1: Double,
    lat2: Double,
    lng2: Double
  ): Double {
    val lat1Rad = Math.toRadians(lat1)
    val lat2Rad = Math.toRadians(lat2)
    val lngDelta = Math.toRadians(lng2 - lng1)
    val y = Math.sin(lngDelta) * Math.cos(lat2Rad)
    val x =
      Math.cos(lat1Rad) * Math.sin(lat2Rad) -
        Math.sin(lat1Rad) * Math.cos(lat2Rad) * Math.cos(lngDelta)
    return (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0
  }

  private fun maybeEmitRouteCompletion(
    latitude: Double,
    longitude: Double,
    sdkReportsFinalArrival: Boolean = false
  ) {
    if (finalArrivalEmitted || guidingOnConnector) {
      return
    }
    val total = activeRouteMeters
    val destinationPoint = destination
    if (total <= 0.0 || destinationPoint == null) {
      return
    }
    val coveredByProgress =
      !progressSnappedAtStart &&
        (gradualFraction >= MIN_ROUTE_COVERED ||
          routeDistanceTraveled >= total * MIN_ROUTE_COVERED)
    val remainingDone =
      !latestDistanceRemaining.isNaN() && latestDistanceRemaining <= FINAL_ARRIVAL_METERS
    val progressDone = coveredByProgress && (remainingDone || sdkReportsFinalArrival)
    val nearDestination =
      !latitude.isNaN() &&
        !longitude.isNaN() &&
        distanceMeters(
          latitude,
          longitude,
          destinationPoint.latitude(),
          destinationPoint.longitude()
        ) <= FINAL_ARRIVAL_METERS
    val odometerDone =
      progressSnappedAtStart &&
        arrivalTraveledMeters >= total * MIN_ROUTE_COVERED &&
        nearDestination
    if (!progressDone && !odometerDone) {
      return
    }
    finalArrivalEmitted = true
    val event = Arguments.createMap()
    event.putInt("index", finalLegIndex)
    event.putDouble("latitude", destinationPoint.latitude())
    event.putDouble("longitude", destinationPoint.longitude())
    context.getJSModule(RCTEventEmitter::class.java).receiveEvent(id, "onArrive", event)
  }

  override fun requestLayout() {
    super.requestLayout()
    post(measureAndLayout)
  }

  private val measureAndLayout = Runnable {
    measure(
      MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
      MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
    )
    layout(left, top, right, bottom)
  }

  private fun routeOptions(
    coordinates: List<Point>,
    geometry: String,
    refreshRoute: Boolean
  ): RouteOptions {
    val indices = mutableListOf<Int>()
    val names = mutableListOf<String>()
    indices.add(0)
    names.add("origin")
    indices.addAll(waypointLegs.map { it.index })
    names.addAll(waypointLegs.map { it.name })
    indices.add(coordinates.count() - 1)
    names.add(destinationTitle)

    return RouteOptions.builder()
      .applyDefaultNavigationOptions()
      .applyLanguageAndVoiceUnitOptions(context)
      .coordinatesList(coordinates)
      .waypointIndicesList(indices)
      .waypointNamesList(names)
      .language(locale.language)
      .steps(true)
      .voiceInstructions(true)
      .bannerInstructions(true)
      .voiceUnits(distanceUnit)
      .profile(travelMode)
      .geometries(geometry)
      .enableRefresh(refreshRoute)
      .build()
  }

  private fun findRoute(coordinates: List<Point>) {
    mapboxNavigation?.setRerouteEnabled(true)
    watchForRouteDelay()
    mapboxNavigation?.requestRoutes(
      routeOptions(
        coordinates,
        DirectionsCriteria.GEOMETRY_POLYLINE6,
        refreshRoute = true
      ),
      object : NavigationRouterCallback {
        override fun onCanceled(routeOptions: RouteOptions, routerOrigin: RouterOrigin) {
          removeCallbacks(routeWatchdog)
        }

        override fun onFailure(reasons: List<RouterFailure>, routeOptions: RouteOptions) {
          removeCallbacks(routeWatchdog)
          reportStartupProblem("Couldn't find a route. The map stays visible.")
        }

        override fun onRoutesReady(routes: List<NavigationRoute>, routerOrigin: RouterOrigin) {
          removeCallbacks(routeWatchdog)
          if (navigationStopped) {
            return
          }
          setRouteAndStartNavigation(routes)
        }
      }
    )
  }

  private fun useCustomDirectionsResponse(coordinates: List<Point>, json: String) {
    thread(name = "CustomDirectionsRoute") {
      try {
        val directionsResponse = DirectionsResponse.fromJson(json)
        val route = directionsResponse.routes()?.firstOrNull()
          ?: throw IllegalStateException("directionsResponse does not contain a route")
        val encoded = route.geometry().orEmpty()
        val reference = directionsResponse.waypoints()?.firstOrNull()?.location() ?: origin
        val precision = route.routeOptions()?.geometries()?.let { format ->
          if (format == DirectionsCriteria.GEOMETRY_POLYLINE) 5 else 6
        } ?: geometryPrecision(encoded, reference)
        if (encoded.isNotBlank()) {
          post {
            if (navigationStopped) {
              return@post
            }
            savedDriveGeometry = encoded
            savedDrivePrecision = precision
            drawPrimaryRouteLine()
          }
        }
        // Parse only after the geometry precision and the response waypoints
        // match. A mismatched request makes libnavigator throw inside
        // parseDirectionsResponse and that exception kills the process.
        // The trip session stays off until this returns, so the parser is not
        // using libnavigator while guidance is already running.
        val options = savedRouteOptions(directionsResponse, coordinates, geometryFormat(precision))
        val routes = NavigationRoute.create(
          directionsResponse,
          options,
          RouterOrigin.Custom()
        )
        if (routes.isEmpty()) {
          throw IllegalStateException("directionsResponse does not contain a route")
        }
        post {
          if (navigationStopped) {
            return@post
          }
          savedDriveRoute = routes.first()
          drawPrimaryRouteLine()
          if (!shouldSimulateRoute && !tripSessionStarted) {
            mapboxNavigation?.startTripSession(withForegroundService = true)
            tripSessionStarted = true
          }
          if (shouldSimulateRoute) {
            mapboxNavigation?.setRerouteEnabled(false)
            setRouteAndStartNavigation(routes)
            return@post
          }
          if (!connectorDecisionStarted) {
            cachedUserPoint()?.let { decideConnectorFrom(it) }
          }
          if (!connectorDecisionStarted) {
            awaitingConnectorDecision = true
            removeCallbacks(gpsWatchdog)
            postDelayed(gpsWatchdog, 12_000L)
          }
          when {
            guidingOnConnector || savedDriveActive -> drawPrimaryRouteLine()
            connectorDecisionStarted && !connectorRequestPending ->
              startSavedDrive(followUser = true)
            else -> showProvisionalSavedDrive()
          }
        }
      } catch (error: Throwable) {
        Log.e("MapboxNavigation", "Saved route: ${error.message}", error)
        post {
          reportStartupProblem(error.message ?: "Unable to read directionsResponse")
        }
      }
    }
  }

  /**
   * The precision whose first point sits on the saved route's first waypoint.
   * Decoding with the other precision still returns coordinates, and passing
   * that precision to the native parser crashes this SDK build.
   */
  private fun geometryPrecision(encoded: String, reference: Point?): Int {
    var bestPrecision = 6
    var bestDistance = Float.MAX_VALUE
    var found = false
    for (precision in intArrayOf(6, 5)) {
      val first = runCatching { LineString.fromPolyline(encoded, precision) }
        .getOrNull()
        ?.coordinates()
        ?.firstOrNull() ?: continue
      if (first.latitude() !in -90.0..90.0 || first.longitude() !in -180.0..180.0) {
        continue
      }
      val distance = if (reference == null) {
        0f
      } else {
        val result = FloatArray(1)
        Location.distanceBetween(
          first.latitude(),
          first.longitude(),
          reference.latitude(),
          reference.longitude(),
          result
        )
        result[0]
      }
      if (!found || distance < bestDistance) {
        found = true
        bestDistance = distance
        bestPrecision = precision
        if (reference == null) {
          break
        }
      }
    }
    return bestPrecision
  }

  private fun geometryFormat(precision: Int): String {
    return if (precision == 5) {
      DirectionsCriteria.GEOMETRY_POLYLINE
    } else {
      DirectionsCriteria.GEOMETRY_POLYLINE6
    }
  }

  /**
   * Options taken from the saved response. Rebuilding them from the screen
   * waypoints asks the native parser for a different route than the JSON holds.
   */
  private fun savedRouteOptions(
    response: DirectionsResponse,
    fallbackCoordinates: List<Point>,
    geometryFormat: String
  ): RouteOptions {
    val embedded = response.routes()?.firstOrNull()?.routeOptions()
    if (embedded != null) {
      return embedded.toBuilder().enableRefresh(false).geometries(geometryFormat).build()
    }
    val points = response.waypoints()?.mapNotNull { it.location() }.orEmpty()
      .ifEmpty { fallbackCoordinates }
    val names = response.waypoints()?.map { it.name() ?: "" }.orEmpty()
      .ifEmpty { List(points.size) { "" } }
    return RouteOptions.builder()
      .coordinatesList(points)
      .waypointIndicesList(points.indices.toList())
      .waypointNamesList(names)
      .overview(DirectionsCriteria.OVERVIEW_FULL)
      .geometries(geometryFormat)
      .profile(travelMode)
      .language(locale.language)
      .steps(true)
      .continueStraight(true)
      .roundaboutExits(true)
      .voiceInstructions(true)
      .bannerInstructions(true)
      .voiceUnits(distanceUnit)
      .enableRefresh(false)
      .build()
  }

  private fun drawPrimaryRouteLine() {
    if (!routeLineLayersReady) {
      return
    }
    val style = binding.mapView.getMapboxMap().getStyle() ?: return
    val driveGeometry =
      if (customizedRoute) {
        savedDriveRoute?.directionsRoute?.geometry() ?: savedDriveGeometry
      } else {
        primaryNavigationRoute?.directionsRoute?.geometry()
      }
    drawRouteMarkers()
    if (!driveGeometry.isNullOrBlank()) {
      drawRouteGeometry(
        style,
        driveGeometry,
        ROUTE_SOURCE_ID,
        ROUTE_LAYER_ID,
        dashed = false,
        precision = if (customizedRoute) savedDrivePrecision else null
      )
    }
    if (customizedRoute && guidingOnConnector) {
      val connectorGeometry = primaryNavigationRoute?.directionsRoute?.geometry()
      if (!connectorGeometry.isNullOrBlank() && connectorGeometry != driveGeometry) {
        drawRouteGeometry(
          style,
          connectorGeometry,
          CONNECTOR_SOURCE_ID,
          CONNECTOR_LAYER_ID,
          dashed = true
        )
      }
    } else {
      clearConnectorLine()
    }
    ensureRouteLineBelowPuck()
  }

  private fun drawRouteGeometry(
    style: com.mapbox.maps.Style,
    encoded: String,
    sourceId: String,
    layerId: String,
    dashed: Boolean,
    precision: Int? = null
  ) {
    val line = decodeRouteLine(encoded, precision) ?: return
    val existingSource = style.getSourceAs<GeoJsonSource>(sourceId)
    if (existingSource == null) {
      style.addSource(geoJsonSource(sourceId) { geometry(line) })
    } else {
      existingSource.geometry(line)
    }
    if (!style.styleLayerExists(layerId)) {
      addRouteLineLayer(style, layerId, sourceId, dashed)
    }
  }

  private fun routeLineLayer(
    layerId: String,
    sourceId: String,
    connector: Boolean,
    casing: Boolean
  ): LineLayer {
    val color =
      when {
        casing -> ROUTE_CASING_COLOR
        connector -> CONNECTOR_COLOR
        else -> DRIVE_LINE_COLOR
      }
    return lineLayer(layerId, sourceId) {
      lineColor(color)
      lineWidth(routeLineWidth(if (casing) 1.5 else 1.0))
      lineCap(LineCap.ROUND)
      lineJoin(LineJoin.ROUND)
    }
  }

  /** Same zoom stops as the Navigation SDK route line. The casing uses a 1.5 multiplier. */
  private fun routeLineWidth(multiplier: Double): Expression {
    val stops = listOf(10.0 to 8.0, 13.0 to 9.0, 16.0 to 11.0, 19.0 to 22.0, 22.0 to 28.0)
    val arguments = mutableListOf(Expression.linear(), Expression.zoom())
    stops.forEach { (zoom, width) ->
      arguments.add(Expression.literal(zoom))
      arguments.add(Expression.literal(width * multiplier))
    }
    return Expression.interpolate(*arguments.toTypedArray())
  }

  private fun addRouteLineLayer(
    style: com.mapbox.maps.Style,
    layerId: String,
    sourceId: String,
    dashed: Boolean
  ) {
    val casingId = if (dashed) CONNECTOR_CASING_LAYER_ID else ROUTE_CASING_LAYER_ID
    val puckLayerId = LocationComponentConstants.LOCATION_INDICATOR_LAYER
    val anchor =
      when {
        dashed && style.styleLayerExists(ROUTE_CASING_LAYER_ID) -> ROUTE_CASING_LAYER_ID
        dashed && style.styleLayerExists(ROUTE_LAYER_ID) -> ROUTE_LAYER_ID
        style.styleLayerExists(ROUTE_MARKER_LAYER_ID) -> ROUTE_MARKER_LAYER_ID
        style.styleLayerExists(puckLayerId) -> puckLayerId
        else -> null
      }
    val casing = routeLineLayer(casingId, sourceId, dashed, casing = true)
    val line = routeLineLayer(layerId, sourceId, dashed, casing = false)
    if (anchor == null) {
      style.addLayer(casing)
      style.addLayer(line)
    } else {
      style.addLayerBelow(casing, anchor)
      style.addLayerBelow(line, anchor)
    }
  }

  private fun ensureRouteLineBelowPuck() {
    val style = binding.mapView.getMapboxMap().getStyle() ?: return
    if (!style.styleLayerExists(ROUTE_LAYER_ID)) {
      return
    }
    val puckLayerId = LocationComponentConstants.LOCATION_INDICATOR_LAYER
    val belowId =
      when {
        style.styleLayerExists(ROUTE_MARKER_LAYER_ID) -> ROUTE_MARKER_LAYER_ID
        style.styleLayerExists(puckLayerId) -> puckLayerId
        else -> return
      }
    val layers = style.styleLayers
    val routeIndex = layers.indexOfFirst { it.id == ROUTE_LAYER_ID }
    val casingIndex = layers.indexOfFirst { it.id == ROUTE_CASING_LAYER_ID }
    val belowIndex = layers.indexOfFirst { it.id == belowId }
    if (
      routeIndex != -1 &&
        belowIndex != -1 &&
        (routeIndex > belowIndex || (casingIndex != -1 && casingIndex > routeIndex))
    ) {
      if (style.styleLayerExists(ROUTE_LAYER_ID)) {
        style.removeStyleLayer(ROUTE_LAYER_ID)
      }
      if (style.styleLayerExists(ROUTE_CASING_LAYER_ID)) {
        style.removeStyleLayer(ROUTE_CASING_LAYER_ID)
      }
      style.addLayerBelow(
        routeLineLayer(ROUTE_CASING_LAYER_ID, ROUTE_SOURCE_ID, connector = false, casing = true),
        belowId
      )
      style.addLayerBelow(
        routeLineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID, connector = false, casing = false),
        belowId
      )
    }
    val driveAnchor =
      if (style.styleLayerExists(ROUTE_CASING_LAYER_ID)) ROUTE_CASING_LAYER_ID else ROUTE_LAYER_ID
    if (style.styleLayerExists(CONNECTOR_LAYER_ID) && style.styleLayerExists(driveAnchor)) {
      val orderedLayers = style.styleLayers
      val connectorIndex = orderedLayers.indexOfFirst { it.id == CONNECTOR_LAYER_ID }
      val connectorCasingIndex = orderedLayers.indexOfFirst { it.id == CONNECTOR_CASING_LAYER_ID }
      val driveIndex = orderedLayers.indexOfFirst { it.id == driveAnchor }
      if (
        connectorIndex != -1 &&
          driveIndex != -1 &&
          (connectorIndex > driveIndex ||
            (connectorCasingIndex != -1 && connectorCasingIndex > connectorIndex))
      ) {
        if (style.styleLayerExists(CONNECTOR_LAYER_ID)) {
          style.removeStyleLayer(CONNECTOR_LAYER_ID)
        }
        if (style.styleLayerExists(CONNECTOR_CASING_LAYER_ID)) {
          style.removeStyleLayer(CONNECTOR_CASING_LAYER_ID)
        }
        style.addLayerBelow(
          routeLineLayer(CONNECTOR_CASING_LAYER_ID, CONNECTOR_SOURCE_ID, connector = true, casing = true),
          driveAnchor
        )
        style.addLayerBelow(
          routeLineLayer(CONNECTOR_LAYER_ID, CONNECTOR_SOURCE_ID, connector = true, casing = false),
          driveAnchor
        )
      }
    }
  }

  private fun decodeRouteLine(encoded: String, precision: Int? = null): LineString? {
    val precisions = if (precision != null) intArrayOf(precision) else intArrayOf(6, 5)
    var lastError: Throwable? = null
    for (value in precisions) {
      try {
        return LineString.fromPolyline(encoded, value)
      } catch (error: Throwable) {
        lastError = error
      }
    }
    Log.e("MapboxNavigation", "Route geometry: ${lastError?.message}", lastError)
    sendErrorToReact(lastError?.message ?: "Unable to draw the route line")
    return null
  }

  private fun clearPrimaryRouteLine() {
    val style = binding.mapView.getMapboxMap().getStyle() ?: return
    if (style.styleLayerExists(ROUTE_LAYER_ID)) {
      style.removeStyleLayer(ROUTE_LAYER_ID)
    }
    if (style.styleLayerExists(ROUTE_CASING_LAYER_ID)) {
      style.removeStyleLayer(ROUTE_CASING_LAYER_ID)
    }
    if (style.styleSourceExists(ROUTE_SOURCE_ID)) {
      style.removeStyleSource(ROUTE_SOURCE_ID)
    }
    clearConnectorLine()
    clearRouteMarkers()
  }

  private fun drawAlternativeRouteLines(routes: List<NavigationRoute>) {
    val style = binding.mapView.getMapboxMap().getStyle() ?: return
    val features =
      if (showContinuousAlternatives && !customizedRoute) {
        routes.drop(1).mapNotNull { route ->
          val encoded = route.directionsRoute.geometry()
          if (encoded.isNullOrBlank()) {
            null
          } else {
            decodeRouteLine(encoded)?.let { Feature.fromGeometry(it) }
          }
        }
      } else {
        emptyList()
      }
    if (features.isEmpty()) {
      clearAlternativeRouteLines(style)
      return
    }
    val collection = FeatureCollection.fromFeatures(features)
    val existingSource = style.getSourceAs<GeoJsonSource>(ALTERNATIVE_SOURCE_ID)
    if (existingSource == null) {
      style.addSource(geoJsonSource(ALTERNATIVE_SOURCE_ID) { featureCollection(collection) })
    } else {
      existingSource.featureCollection(collection)
    }
    if (style.styleLayerExists(ALTERNATIVE_LAYER_ID)) {
      return
    }
    val casing =
      lineLayer(ALTERNATIVE_CASING_LAYER_ID, ALTERNATIVE_SOURCE_ID) {
        lineColor(ALTERNATIVE_CASING_COLOR)
        lineWidth(routeLineWidth(1.2))
        lineCap(LineCap.ROUND)
        lineJoin(LineJoin.ROUND)
      }
    val line =
      lineLayer(ALTERNATIVE_LAYER_ID, ALTERNATIVE_SOURCE_ID) {
        lineColor(ALTERNATIVE_COLOR)
        lineWidth(routeLineWidth(0.8))
        lineCap(LineCap.ROUND)
        lineJoin(LineJoin.ROUND)
      }
    val anchor =
      when {
        style.styleLayerExists(ROUTE_CASING_LAYER_ID) -> ROUTE_CASING_LAYER_ID
        style.styleLayerExists(ROUTE_LAYER_ID) -> ROUTE_LAYER_ID
        else -> null
      }
    if (anchor == null) {
      style.addLayer(casing)
      style.addLayer(line)
    } else {
      style.addLayerBelow(casing, anchor)
      style.addLayerBelow(line, anchor)
    }
  }

  private fun clearAlternativeRouteLines(style: com.mapbox.maps.Style? = null) {
    val mapStyle = style ?: binding.mapView.getMapboxMap().getStyle() ?: return
    if (mapStyle.styleLayerExists(ALTERNATIVE_LAYER_ID)) {
      mapStyle.removeStyleLayer(ALTERNATIVE_LAYER_ID)
    }
    if (mapStyle.styleLayerExists(ALTERNATIVE_CASING_LAYER_ID)) {
      mapStyle.removeStyleLayer(ALTERNATIVE_CASING_LAYER_ID)
    }
    if (mapStyle.styleSourceExists(ALTERNATIVE_SOURCE_ID)) {
      mapStyle.removeStyleSource(ALTERNATIVE_SOURCE_ID)
    }
  }

  private fun clearConnectorLine() {
    val style = binding.mapView.getMapboxMap().getStyle() ?: return
    if (style.styleLayerExists(CONNECTOR_LAYER_ID)) {
      style.removeStyleLayer(CONNECTOR_LAYER_ID)
    }
    if (style.styleLayerExists(CONNECTOR_CASING_LAYER_ID)) {
      style.removeStyleLayer(CONNECTOR_CASING_LAYER_ID)
    }
    if (style.styleSourceExists(CONNECTOR_SOURCE_ID)) {
      style.removeStyleSource(CONNECTOR_SOURCE_ID)
    }
  }

  private fun drawRouteMarkers() {
    val manager = routeAnnotationManager() ?: return
    clearRouteMarkers()
    val markers = mutableListOf<PointAnnotationOptions>()
    origin?.let { point ->
      markers.add(routeMarker(point, routeEndpointBitmap(isOrigin = true), locationLabel(null, point)))
    }
    waypoints.forEachIndexed { index, point ->
      val providedName = waypointLegs.getOrNull(index)?.name
      markers.add(
        routeMarker(point, numberedWaypointBitmap(index + 1), locationLabel(providedName, point))
      )
    }
    destination?.let { point ->
      markers.add(
        routeMarker(point, destinationPinBitmap(), locationLabel(destinationTitle, point))
          .withIconAnchor(IconAnchor.CENTER)
      )
    }
    if (markers.isEmpty()) {
      return
    }
    routeMarkerAnnotations.addAll(manager.create(markers))
  }

  private fun routeAnnotationManager(): PointAnnotationManager? {
    if (!routeLineLayersReady) {
      return null
    }
    if (routeAnnotationManager == null) {
      val puckLayerId = LocationComponentConstants.LOCATION_INDICATOR_LAYER
      val puckReady =
        binding.mapView.getMapboxMap().getStyle()?.styleLayerExists(puckLayerId) == true
      routeAnnotationManager =
        binding.mapView.annotations
          .createPointAnnotationManager(
            AnnotationConfig(
              belowLayerId = if (puckReady) puckLayerId else null,
              layerId = ROUTE_MARKER_LAYER_ID,
            )
          )
          .apply {
            iconPitchAlignment = IconPitchAlignment.VIEWPORT
            iconAllowOverlap = true
            iconIgnorePlacement = true
            addClickListener(
              object : OnPointAnnotationClickListener {
                override fun onAnnotationClick(annotation: PointAnnotation): Boolean {
                  val title =
                    annotation.getData()?.takeIf { it.isJsonObject }?.asJsonObject?.get("title")?.asString
                  if (!title.isNullOrBlank()) {
                    showWaypointCallout(title, annotation.point)
                  }
                  return true
                }
              }
            )
          }
    }
    return routeAnnotationManager
  }

  private fun routeMarker(point: Point, icon: Bitmap, title: String): PointAnnotationOptions {
    val data = JsonObject()
    data.addProperty("title", title)
    return PointAnnotationOptions().withPoint(point).withIconImage(icon).withData(data)
  }

  private fun locationLabel(name: String?, point: Point): String {
    val trimmed = name?.trim().orEmpty()
    val synthetic = trimmed.startsWith("waypoint-") || trimmed.toIntOrNull() != null
    if (trimmed.isNotEmpty() && !synthetic) {
      return trimmed
    }
    return String.format(Locale.US, "%.5f, %.5f", point.latitude(), point.longitude())
  }

  private fun showWaypointCallout(title: String, point: Point) {
    val mapView = binding.mapView
    dismissWaypointCallout()
    val callout = WaypointCalloutView(context, title)
    waypointCalloutShownAt = android.os.SystemClock.uptimeMillis()
    mapView.viewAnnotationManager.addViewAnnotation(
      callout,
      ViewAnnotationOptions.Builder()
        .geometry(point)
        .width(callout.calloutWidth)
        .height(callout.calloutHeight)
        .anchor(ViewAnnotationAnchor.BOTTOM)
        .allowOverlap(true)
        .selected(true)
        .offsetY((11 * pixelDensity).toInt())
        .build()
    )
    waypointCallout = callout
  }

  private fun dismissWaypointCallout() {
    waypointCallout?.let { binding.mapView.viewAnnotationManager.removeViewAnnotation(it) }
    waypointCallout = null
  }

  private fun dismissWaypointCalloutFromMapTap() {
    val shownAt = waypointCalloutShownAt
    binding.mapView.post {
      if (waypointCalloutShownAt != shownAt) {
        return@post
      }
      if (android.os.SystemClock.uptimeMillis() - waypointCalloutShownAt < 200L) {
        return@post
      }
      dismissWaypointCallout()
    }
  }

  private fun clearRouteMarkers() {
    val manager = routeAnnotationManager ?: return
    if (routeMarkerAnnotations.isEmpty()) {
      return
    }
    manager.delete(routeMarkerAnnotations)
    routeMarkerAnnotations.clear()
  }

  private fun destinationPinBitmap(): Bitmap {
    destinationPinBitmap?.let { return it }
    val decoded =
      BitmapFactory.decodeResource(context.resources, R.drawable.mapbox_destination_pin)
    if (decoded != null) {
      destinationPinBitmap = decoded
      return decoded
    }
    return routeEndpointBitmap(isOrigin = false)
  }

  private fun routeEndpointBitmap(isOrigin: Boolean): Bitmap {
    val resId =
      if (isOrigin) {
        com.mapbox.navigation.ui.base.R.drawable.mapbox_ic_route_origin
      } else {
        com.mapbox.navigation.ui.base.R.drawable.mapbox_ic_route_destination
      }
    val drawable = AppCompatResources.getDrawable(context, resId)
    val size = (22f * pixelDensity).toInt().coerceAtLeast(44)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    if (drawable == null) {
      return bitmap
    }
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bitmap
  }

  private fun numberedWaypointBitmap(number: Int): Bitmap {
    waypointNumberBitmaps[number]?.let { return it }
    val size = (30f * pixelDensity).toInt().coerceAtLeast(56)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = size / 2f
    val strokeWidth = 2f * pixelDensity
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      style = Paint.Style.FILL
    }
    canvas.drawCircle(radius, radius, radius - strokeWidth, fill)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#263D57")
      style = Paint.Style.STROKE
      this.strokeWidth = strokeWidth
    }
    canvas.drawCircle(radius, radius, radius - strokeWidth, stroke)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#263D57")
      textAlign = Paint.Align.CENTER
      textSize = size * 0.46f
      typeface = Typeface.DEFAULT_BOLD
    }
    val label = number.toString()
    val baseline = radius - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, radius, baseline, textPaint)
    waypointNumberBitmaps[number] = bitmap
    return bitmap
  }

  private var connectorRequestPending = false

  private val styleWatchdog = Runnable {
    if (!routeLineLayersReady) {
      recoverMapStyle("The map style did not load.")
    }
  }

  private val styleRetry = Runnable {
    if (routeLineLayersReady) {
      return@Runnable
    }
    mapStyleLoadStarted = false
    mapStyleAttempts = 0
    ensureMapStyle()
  }

  private val gpsWatchdog = Runnable {
    if (awaitingConnectorDecision && primaryNavigationRoute == null && !savedDriveActive) {
      showToast("Still waiting for GPS. The map is showing the route start.")
    }
  }

  private val routeWatchdog = Runnable {
    if (navigationStopped || primaryNavigationRoute != null || savedDriveActive) {
      return@Runnable
    }
    if (connectorRequestPending) {
      connectorRequestPending = false
      showToast("Connector route timed out. Starting the saved route.")
      startSavedDrive(followUser = false)
      return@Runnable
    }
    if (!routeDelayNotified) {
      routeDelayNotified = true
      showToast("Still looking for a route. The map stays visible.")
    }
  }

  /**
   * Loads the day style as soon as the view exists. A failed or stalled load is
   * retried so the map does not stay blank. The style is never loaded a second
   * time after it succeeds, because that clears the visible map.
   */
  private fun ensureMapStyle() {
    if (mapStyleLoadStarted || routeLineLayersReady) {
      return
    }
    mapStyleLoadStarted = true
    removeCallbacks(styleWatchdog)
    postDelayed(styleWatchdog, 12_000L)
    binding.mapView.getMapboxMap().loadStyleUri(
      NavigationStyles.NAVIGATION_DAY_STYLE,
      { _ ->
        removeCallbacks(styleWatchdog)
        mapStyleAttempts = 0
        routeLineLayersReady = true
        drawPrimaryRouteLine()
        if (primaryNavigationRoute != null) {
          frameRouteCamera()
        } else {
          frameStartupCamera()
        }
      },
      object : OnMapLoadErrorListener {
        override fun onMapLoadError(eventData: MapLoadingErrorEventData) {
          if (eventData.type == MapLoadErrorType.STYLE) {
            post { recoverMapStyle(eventData.message.orEmpty()) }
          }
        }
      }
    )
  }

  private fun recoverMapStyle(message: String) {
    if (routeLineLayersReady) {
      return
    }
    if (mapStyleAttempts >= 3) {
      if (!mapStyleFailureNotified) {
        mapStyleFailureNotified = true
        reportStartupProblem(message.ifBlank { "Couldn't load the map. Check your connection." })
      }
      removeCallbacks(styleRetry)
      postDelayed(styleRetry, 15_000L)
      return
    }
    mapStyleAttempts += 1
    mapStyleLoadStarted = false
    if (!mapStyleFailureNotified) {
      showToast("Map is taking a while to load. Retrying.")
    }
    postDelayed({ ensureMapStyle() }, 1_500L)
  }

  private fun watchForRouteDelay() {
    removeCallbacks(routeWatchdog)
    postDelayed(routeWatchdog, 20_000L)
  }

  private fun reportStartupProblem(message: String) {
    sendErrorToReact(message)
    showToast(message)
  }

  private fun showToast(message: String) {
    post {
      Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
    }
  }

  private fun frameStartupCamera() {
    if (!routeLineLayersReady || startupCameraApplied || primaryNavigationRoute != null) {
      return
    }
    val point = origin ?: return
    startupCameraApplied = true
    binding.mapView.getMapboxMap().setCamera(
      CameraOptions.Builder().center(point).zoom(14.0).build()
    )
  }

  private fun shouldFollowNavigationCamera(): Boolean {
    return !customizedRoute || guidingOnConnector || followCustomDrive
  }

  private fun frameRouteCamera() {
    if (navigationStopped || userPausedFollow) {
      return
    }
    cancelAutoResume()
    val transition =
      NavigationCameraTransitionOptions.Builder()
        .maxDuration(0)
        .build()
    if (shouldFollowNavigationCamera()) {
      navigationCamera.requestNavigationCameraToFollowing(stateTransitionOptions = transition)
      return
    }
    // Saved routes stay in overview so the whole line is on screen, instead of
    // a close follow zoom that leaves the route under the puck.
    navigationCamera.requestNavigationCameraToOverview(stateTransitionOptions = transition)
  }

  @OptIn(ExperimentalPreviewMapboxNavigationAPI::class)
  private fun startRouteSimulation(route: NavigationRoute) {
    val navigation = mapboxNavigation ?: return
    val replayEvents = ReplayRouteMapper().mapDirectionsRouteGeometry(route.directionsRoute)
    if (replayEvents.isEmpty()) {
      navigation.startTripSession(withForegroundService = true)
      return
    }
    navigation.startReplayTripSession(true)
    navigation.mapboxReplayer.clearEvents()
    navigation.mapboxReplayer.pushEvents(replayEvents)
    navigation.mapboxReplayer.playFirstLocation()
    navigation.mapboxReplayer.play()
  }

  @SuppressLint("MissingPermission")
  private fun routesForNavigation(routes: List<NavigationRoute>): List<NavigationRoute> {
    if (routes.isEmpty() || !showContinuousAlternatives || customizedRoute) {
      return routes.take(1)
    }
    return routes
  }

  private fun setRouteAndStartNavigation(routes: List<NavigationRoute>) {
    if (navigationStopped || routes.isEmpty()) {
      return
    }
    val activeRoutes = routesForNavigation(routes)
    // set routes, where the first route in the list is the primary route that
    // will be used for active guidance
    drawnAlternativeIds = activeRoutes.drop(1).map { it.id }
    resetArrivalProgress(activeRoutes.first())
    mapboxNavigation?.setNavigationRoutes(activeRoutes)
    if (!customizedRoute && showContinuousAlternatives) {
      mapboxNavigation?.requestAlternativeRoutes()
    }

    // show UI elements
    binding.soundButton.visibility = VISIBLE
    applyAlternativeRouteButton()
    binding.tripProgressCard.visibility = if (showBottomBanner) VISIBLE else INVISIBLE

    // move the camera to overview when new route is available
    //    navigationCamera.requestNavigationCameraToOverview()
    if (shouldSimulateRoute) {
      startRouteSimulation(routes.first())
    } else if (!tripSessionStarted) {
      mapboxNavigation?.startTripSession(withForegroundService = true)
      tripSessionStarted = true
    }
  }

  private fun distanceMeters(
    lat1: Double,
    lng1: Double,
    lat2: Double,
    lng2: Double
  ): Double {
    val result = FloatArray(1)
    Location.distanceBetween(lat1, lng1, lat2, lng2, result)
    return result[0].toDouble()
  }

  private fun distanceToOriginMeters(latitude: Double, longitude: Double): Float {
    val driveOrigin = origin ?: return Float.MAX_VALUE
    val result = FloatArray(1)
    Location.distanceBetween(
      latitude,
      longitude,
      driveOrigin.latitude(),
      driveOrigin.longitude(),
      result
    )
    return result[0]
  }

  private var connectorDecisionStarted = false
  private var provisionalSavedDrive = false

  /**
   * A fix from the last few minutes is enough to choose the connector and to
   * open that request before the saved route has finished parsing.
   */
  @SuppressLint("MissingPermission")
  private fun cachedUserPoint(): Point? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val best =
      listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
      ).mapNotNull { provider ->
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
      }.maxByOrNull { it.time } ?: return null
    if (System.currentTimeMillis() - best.time > 10 * 60 * 1000L) {
      return null
    }
    return Point.fromLngLat(best.longitude, best.latitude)
  }

  private fun decideConnectorFrom(user: Point) {
    if (navigationStopped || connectorDecisionStarted || savedDriveActive || shouldSimulateRoute) {
      return
    }
    connectorDecisionStarted = true
    awaitingConnectorDecision = false
    removeCallbacks(gpsWatchdog)
    if (distanceToOriginMeters(user.latitude(), user.longitude()) <= ORIGIN_ARRIVAL_METERS) {
      startSavedDrive(followUser = true)
    } else {
      requestConnectorRoute(user)
    }
  }

  /**
   * Shows the saved route as soon as it has been read locally. The connector,
   * when one is needed, replaces this route in place. The map does not go back
   * to the bare style while that request is in flight.
   */
  private fun showProvisionalSavedDrive() {
    if (navigationStopped || provisionalSavedDrive || savedDriveActive || guidingOnConnector) {
      return
    }
    val saved = savedDriveRoute ?: return
    provisionalSavedDrive = true
    mapboxNavigation?.setRerouteEnabled(false)
    setRouteAndStartNavigation(listOf(saved))
  }

  private fun requestConnectorRoute(user: Point) {
    connectorRequestPending = true
    watchForRouteDelay()
    val driveOrigin = origin ?: run {
      connectorRequestPending = false
      removeCallbacks(routeWatchdog)
      return
    }
    // Default navigation options add per-segment annotations. On a long
    // connector those dominate the response and delay the handoff. Steps,
    // banners, and voice are what guidance uses; the line is the overview.
    val connectorOptions =
      RouteOptions.builder()
        .applyLanguageAndVoiceUnitOptions(context)
        .coordinatesList(listOf(user, driveOrigin))
        .overview(DirectionsCriteria.OVERVIEW_FULL)
        .geometries(DirectionsCriteria.GEOMETRY_POLYLINE6)
        .profile(travelMode)
        .language(locale.language)
        .steps(true)
        .continueStraight(true)
        .roundaboutExits(true)
        .voiceInstructions(true)
        .bannerInstructions(true)
        .voiceUnits(distanceUnit)
        // Refresh is applied inside libnavigator and crashes this SDK build.
        .enableRefresh(false)
        .build()
    mapboxNavigation?.setRerouteEnabled(true)
    // requestRoutes() builds the route inside libnavigator. On this SDK that
    // onboard build segfaults as soon as the connector response arrives, which
    // kills the process while the preview map is handing off to guidance.
    // Fetch the route outside the navigator and apply it like the saved drive.
    val accessToken = ResourceOptionsManager.getDefault(context).resourceOptions.accessToken
    if (accessToken.isNullOrBlank()) {
      connectorRequestPending = false
      removeCallbacks(routeWatchdog)
      showToast("Couldn't get the connector route. Starting the saved route.")
      startSavedDrive(followUser = false)
      return
    }
    val directions =
      MapboxDirections.builder()
        .accessToken(accessToken)
        .routeOptions(connectorOptions)
        .build()
    connectorDirections = directions
    directions.enqueueCall(
        object : retrofit2.Callback<DirectionsResponse> {
          override fun onResponse(
            call: retrofit2.Call<DirectionsResponse>,
            response: retrofit2.Response<DirectionsResponse>
          ) {
            val routes =
              try {
                val body = response.body()
                if (!response.isSuccessful || body == null || body.routes().isNullOrEmpty()) {
                  null
                } else {
                  NavigationRoute.create(body, connectorOptions, RouterOrigin.Custom())
                }
              } catch (error: Throwable) {
                Log.e("MapboxNavigation", "Connector route failed: ${error.message}", error)
                null
              }
            post {
              if (navigationStopped || !connectorRequestPending || savedDriveActive) {
                return@post
              }
              connectorRequestPending = false
              connectorDirections = null
              removeCallbacks(routeWatchdog)
              if (routes.isNullOrEmpty()) {
                showToast("Couldn't get the connector route. Starting the saved route.")
                startSavedDrive(followUser = false)
                return@post
              }
              provisionalSavedDrive = false
              mapboxNavigation?.setRerouteEnabled(true)
              guidingOnConnector = true
              followCustomDrive = true
              setRouteAndStartNavigation(routes)
            }
          }

          override fun onFailure(call: retrofit2.Call<DirectionsResponse>, error: Throwable) {
            Log.e("MapboxNavigation", "Connector route failed: ${error.message}", error)
            post {
              if (navigationStopped || !connectorRequestPending || savedDriveActive) {
                return@post
              }
              connectorRequestPending = false
              connectorDirections = null
              removeCallbacks(routeWatchdog)
              showToast("Couldn't get the connector route. Starting the saved route.")
              startSavedDrive(followUser = false)
            }
          }
        }
      )
  }

  private fun startSavedDrive(followUser: Boolean) {
    if (navigationStopped || savedDriveActive) {
      return
    }
    val saved = savedDriveRoute ?: return
    provisionalSavedDrive = false
    savedDriveActive = true
    guidingOnConnector = false
    followCustomDrive = followUser
    mapboxNavigation?.setRerouteEnabled(false)
    clearConnectorLine()
    setRouteAndStartNavigation(listOf(saved))
  }

  private fun startRoute() {
    if (navigationStopped) {
      return
    }
    val navigation = mapboxNavigation ?: return
    if (!observersRegistered) {
      navigation.registerRoutesObserver(routesObserver)
      navigation.registerArrivalObserver(arrivalObserver)
      navigation.registerRouteProgressObserver(routeProgressObserver)
      navigation.registerLocationObserver(locationObserver)
      navigation.registerVoiceInstructionsObserver(voiceInstructionsObserver)
      observersRegistered = true
    }
    if (!alternativesObserverRegistered) {
      navigation.registerRouteAlternativesObserver(alternativesObserver)
      alternativesObserverRegistered = true
    }

    // Create a list of coordinates that includes origin, destination
    val coordinatesList = mutableListOf<Point>()
    this.origin?.let { coordinatesList.add(it) }
    this.waypoints.let { coordinatesList.addAll(waypoints) }
    this.destination?.let { coordinatesList.add(it) }

    if (customizedRoute) {
      val json = directionsResponse
      if (json.isNullOrBlank()) {
        reportStartupProblem("A saved route is required to start navigation.")
        return
      }
      useCustomDirectionsResponse(coordinatesList, json)
    } else {
      findRoute(coordinatesList)
    }
  }

  private fun scheduleNavigation() {
    if (navigationStartRequested) {
      return
    }
    if (navigationStopped) {
      return
    }
    post {
      if (navigationStopped || navigationStartRequested || origin == null || destination == null) {
        return@post
      }
      if (customizedRoute && directionsResponse.isNullOrBlank()) {
        if (!directionsWaitNotified) {
          directionsWaitNotified = true
          postDelayed({
            if (customizedRoute && directionsResponse.isNullOrBlank() && !navigationStartRequested) {
              showToast("Waiting for the saved route. The map stays visible.")
            }
          }, 12_000L)
        }
        return@post
      }
      navigationStartRequested = true
      initNavigation()
    }
  }

  override fun onDetachedFromWindow() {
    stopNavigation()
    super.onDetachedFromWindow()
  }

  private fun sendErrorToReact(error: String?) {
    val event = Arguments.createMap()
    event.putString("error", error)
    context.getJSModule(RCTEventEmitter::class.java).receiveEvent(id, "onError", event)
  }

  fun onDropViewInstance() {
    stopNavigation()
  }

  fun setStartOrigin(origin: Point?) {
    this.origin = origin
    frameStartupCamera()
    scheduleNavigation()
  }

  fun setDestination(destination: Point?) {
    this.destination = destination
    scheduleNavigation()
  }

  fun setDestinationTitle(title: String) {
    this.destinationTitle = title
  }

  fun setWaypointLegs(legs: List<WaypointLegs>) {
    this.waypointLegs = legs
  }

  fun setWaypoints(waypoints: List<Point>) {
    this.waypoints = waypoints
  }

  fun setDirectionUnit(unit: String) {
    this.distanceUnit = unit
    scheduleNavigation()
  }

  fun setCustomizedRoute(value: Boolean) {
    this.customizedRoute = value
    scheduleNavigation()
  }

  private fun applyAlternativeRouteButton() {
    if (navigationStopped) {
      return
    }
    val navigating = primaryNavigationRoute != null || tripSessionStarted
    binding.routeOverview.visibility =
      if (showContinuousAlternatives && navigating) View.VISIBLE else View.GONE
  }

  fun setShowContinuousAlternatives(value: Boolean) {
    if (showContinuousAlternatives == value) {
      applyAlternativeRouteButton()
      return
    }
    showContinuousAlternatives = value
    applyAlternativeRouteButton()
    if (navigationStopped || customizedRoute) {
      clearAlternativeRouteLines()
      return
    }
    val primary = primaryNavigationRoute ?: return
    if (!value) {
      drawnAlternativeIds = emptyList()
      mapboxNavigation?.setNavigationRoutes(listOf(primary))
      clearAlternativeRouteLines()
    } else {
      mapboxNavigation?.requestAlternativeRoutes()
    }
  }

  fun setShowBottomBanner(value: Boolean) {
    showBottomBanner = value
    if (navigationStopped) {
      return
    }
    if (primaryNavigationRoute != null || tripSessionStarted) {
      binding.tripProgressCard.visibility = if (value) VISIBLE else INVISIBLE
    }
  }

  fun setShowMapboxLogo(value: Boolean) {
    showMapboxLogo = value
    applyMapOrnaments()
  }

  fun setShowAttributionButton(value: Boolean) {
    showAttributionButton = value
    applyMapOrnaments()
  }

  private fun applyMapOrnaments() {
    binding.mapView.logo.enabled = showMapboxLogo
    binding.mapView.attribution.enabled = showAttributionButton
  }

  fun setShowUserName(value: Boolean) {
    if (showUserName == value) {
      return
    }
    showUserName = value
    usernameOnRightById.clear()
    if (latestParticipants.isNotEmpty()) {
      participantsDidUpdate(latestParticipants)
    }
  }

  fun setShouldSimulateRoute(value: Boolean) {
    val changed = this.shouldSimulateRoute != value
    this.shouldSimulateRoute = value
    if (changed && value && primaryNavigationRoute != null) {
      frameRouteCamera()
    }
  }

  fun setDirectionsResponse(value: String?) {
    this.directionsResponse = value
    scheduleNavigation()
  }

  fun setLocal(language: String) {
    val locals = language.split("-")
    when (locals.size) {
      1 -> locale = Locale(locals.first())
      2 -> locale = Locale(locals.first(), locals.last())
    }
  }

  fun setMute(mute: Boolean) {
    this.isVoiceInstructionsMuted = mute
  }

  fun setShowCancelButton(show: Boolean) {
    binding.stop.visibility = if (show) VISIBLE else INVISIBLE
  }

  fun setTravelMode(mode: String) {
    travelMode =
      when (mode.lowercase()) {
        "walking" -> DirectionsCriteria.PROFILE_WALKING
        "cycling" -> DirectionsCriteria.PROFILE_CYCLING
        "driving" -> DirectionsCriteria.PROFILE_DRIVING
        "driving-traffic" -> DirectionsCriteria.PROFILE_DRIVING_TRAFFIC
        else -> DirectionsCriteria.PROFILE_DRIVING_TRAFFIC
      }
  }

  override fun participantsDidUpdate(list: List<Map<String, Any>>) {
    latestParticipants = list
    runOnUiThread {
      val mapView = binding.mapView ?: return@runOnUiThread
      if (pointAnnotationManager == null) {
        pointAnnotationManager =
          mapView.annotations.createPointAnnotationManager().apply {
            iconPitchAlignment = IconPitchAlignment.MAP
          }
      }
      val nameOnRightById = if (showUserName) {
        observeCameraForMarkerLayout()
        usernameSides(list)
      } else {
        emptyMap()
      }
      if (showUserName && refreshingMarkersForCamera && nameOnRightById == usernameOnRightById) {
        return@runOnUiThread
      }
      if (showUserName) {
        usernameOnRightById.clear()
        usernameOnRightById.putAll(nameOnRightById)
      }
      val annotations = ArrayList<PointAnnotation>()
      list.forEach { user ->
        val id = user["id"] as? String ?: return@forEach
        val userName =
          (user["userName"] as? String)?.takeIf { it.isNotBlank() }
            ?: (user["displayName"] as? String)
            ?: ""
        val lat = user["lat"] as? Double ?: return@forEach
        val lng = user["lng"] as? Double ?: return@forEach
        val imageUrl = user["imageUrl"] as? String ?: ""
        var bitmap: Bitmap? = null
        val newPoint = Point.fromLngLat(lng, lat)

        val imageUrlLocal = cacheManager.get(id)
        if (imageUrlLocal == null) {
          if (imageUrl.isNotBlank()) {
            downloadImageToTemp(context, imageUrl, id) { response ->
              val result = response.getOrNull()
              if (result == null) {
                Log.e("ImageLoader", "Failed to download participant image")
              } else if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                cacheManager.put(id, result.second)
                bitmap = result.first
              } else {
                runOnUiThread {
                  cacheManager.put(id, result.second)
                  participantsDidUpdate(latestParticipants)
                }
              }
            }
          }
        } else {
          bitmap = BitmapFactory.decodeFile(imageUrlLocal.path)
        }

        val visibleName = if (showUserName) userName else ""
        val nameOnRight = if (showUserName) nameOnRightById[id] ?: true else true
        val imageKey =
          if (visibleName.isBlank()) {
            "${if (bitmap != null) "photo" else "pending"}:avatar"
          } else {
            "${if (bitmap != null) "photo" else "pending"}:$visibleName:${if (nameOnRight) "right" else "left"}"
          }
        var existingAnnotation = userAnnotations[id]
        if (existingAnnotation != null && markerImageKeys[id] != imageKey) {
          animators[id]?.cancel()
          pointAnnotationManager?.delete(existingAnnotation)
          userAnnotations.remove(id)
          existingAnnotation = null
        }
        val currentAnnotation = existingAnnotation
        if (currentAnnotation != null) {
          animators[id]?.cancel()
          val animator =
            ValueAnimator.ofObject(CarEvaluator(), currentAnnotation.point, newPoint).apply {
              duration = 1000L
              interpolator = LinearInterpolator()
              addUpdateListener { valueAnimator ->
                val animatedPoint = valueAnimator.animatedValue as Point
                currentAnnotation.point = animatedPoint
                pointAnnotationManager?.update(listOf(currentAnnotation))
              }
              start()
            }
          animators[id] = animator
        } else {
          val marker = participantMarkerBitmap(bitmap, visibleName, nameOnRight) ?: return@forEach
          val options =
            PointAnnotationOptions()
              .withPoint(newPoint)
              .withIconImage(marker)
              .withIconAnchor(IconAnchor.CENTER)
              .withIconOffset(listOf(0.0, 0.0))
          val annotation = pointAnnotationManager!!.create(options)
          annotations.add(annotation)
          userAnnotations[id] = annotation
          markerImageKeys[id] = imageKey
        }
      }
      if (annotations.isNotEmpty()) {
        pointAnnotationManager?.update(annotations)
      }
    }
  }

  private fun observeCameraForMarkerLayout() {
    if (observingCameraLayout) return
    observingCameraLayout = true
    binding.mapView.getMapboxMap().addOnCameraChangeListener(cameraLayoutListener)
  }

  private fun scheduleMarkerLayoutRefresh() {
    if (markerLayoutRefreshScheduled || !showUserName) return
    markerLayoutRefreshScheduled = true
    postDelayed(markerLayoutRefresh, 2000)
  }

  private fun noteMapInteraction() {
    userPausedFollow = true
    if (!cameraIsFollowing) {
      scheduleAutoResume()
    }
  }

  private fun scheduleAutoResume() {
    removeCallbacks(autoResumeRunnable)
    postDelayed(autoResumeRunnable, 10_000)
  }

  private fun cancelAutoResume() {
    removeCallbacks(autoResumeRunnable)
  }

  private data class UsernameBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
  ) {
    fun overlapArea(other: UsernameBox): Float {
      val width = minOf(right, other.right) - maxOf(left, other.left)
      val height = minOf(bottom, other.bottom) - maxOf(top, other.top)
      if (width <= 0f || height <= 0f) return 0f
      return width * height
    }

    fun padded(): UsernameBox {
      return UsernameBox(left - 1f, top - 1f, right + 1f, bottom + 1f)
    }
  }

  private fun usernameSides(list: List<Map<String, Any>>): Map<String, Boolean> {
    val ordered =
      list.mapNotNull { user ->
        val id = user["id"] as? String ?: return@mapNotNull null
        val lat = user["lat"] as? Double ?: return@mapNotNull null
        val lng = user["lng"] as? Double ?: return@mapNotNull null
        val userName =
          (user["userName"] as? String)?.takeIf { it.isNotBlank() }
            ?: (user["displayName"] as? String)
            ?: ""
        id to Triple(lat, lng, userName)
      }.sortedBy { it.first }
    val occupied = mutableListOf<UsernameBox>()
    val sides = linkedMapOf<String, Boolean>()
    for ((id, info) in ordered) {
      val (lat, lng, userName) = info
      val pill = usernamePillSize(userName) ?: continue
      val center = markerScreenCenter(lng, lat)
      if (center == null) {
        sides[id] = usernameOnRightById[id] ?: true
        continue
      }
      val rightBox = usernamePillBox(center.first, center.second, pill.first, pill.second, true)
      val leftBox = usernamePillBox(center.first, center.second, pill.first, pill.second, false)
      val rightOverlap =
        occupied.sumOf { it.padded().overlapArea(rightBox.padded()).toDouble() }.toFloat()
      val leftOverlap =
        occupied.sumOf { it.padded().overlapArea(leftBox.padded()).toDouble() }.toFloat()
      val nameOnRight = chooseUsernameSide(usernameOnRightById[id], rightOverlap, leftOverlap)
      sides[id] = nameOnRight
      occupied.add(if (nameOnRight) rightBox else leftBox)
    }
    return sides
  }

  private fun chooseUsernameSide(
    previous: Boolean?,
    rightOverlap: Float,
    leftOverlap: Float
  ): Boolean {
    if (previous != null) {
      val previousOverlap = if (previous) rightOverlap else leftOverlap
      val otherOverlap = if (previous) leftOverlap else rightOverlap
      if (previousOverlap <= 0f) return previous
      if (otherOverlap < previousOverlap) return !previous
      return previous
    }
    if (rightOverlap <= 0f) return true
    if (leftOverlap <= 0f) return false
    return leftOverlap >= rightOverlap
  }

  private fun markerScreenCenter(lng: Double, lat: Double): Pair<Float, Float>? {
    if (binding.mapView.width <= 1 || binding.mapView.height <= 1) return null
    return try {
      val screen = binding.mapView.getMapboxMap().pixelForCoordinate(Point.fromLngLat(lng, lat))
      if (!screen.x.isFinite() || !screen.y.isFinite()) {
        null
      } else {
        screen.x.toFloat() to screen.y.toFloat()
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun usernamePillBox(
    centerX: Float,
    centerY: Float,
    pillWidth: Float,
    pillHeight: Float,
    nameOnRight: Boolean
  ): UsernameBox {
    val gap = 8f
    val top = centerY - (AVATAR_SIZE / 2f)
    val left =
      if (nameOnRight) {
        centerX + (AVATAR_SIZE / 2f) + gap
      } else {
        centerX - (AVATAR_SIZE / 2f) - gap - pillWidth
      }
    return UsernameBox(left, top, left + pillWidth, top + pillHeight)
  }

  private fun usernamePillSize(userName: String): Pair<Float, Float>? {
    val trimmed =
      userName.trim().let { name ->
        if (name.length <= MAX_USERNAME_CHARS) name else name.take(MAX_USERNAME_CHARS - 1) + "…"
      }
    if (trimmed.isEmpty()) return null
    val textPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = USERNAME_TEXT_SIZE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val textWidth = textPaint.measureText(trimmed)
    val textHeight = textPaint.fontMetrics.descent - textPaint.fontMetrics.ascent
    return (textWidth + 28f) to (textHeight + 16f)
  }

  private fun participantMarkerBitmap(
    avatar: Bitmap?,
    userName: String,
    nameOnRight: Boolean = true
  ): Bitmap? {
    val trimmedName =
      userName.trim().let { name ->
        if (name.length <= MAX_USERNAME_CHARS) name else name.take(MAX_USERNAME_CHARS - 1) + "…"
      }
    val avatarBitmap = avatarAtMarkerSize(avatar ?: placeholderAvatar(AVATAR_SIZE))
    if (trimmedName.isEmpty()) return avatarBitmap

    val horizontalPadding = 14f
    val verticalPadding = 8f
    val gap = 8f
    val textPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1C1C1D")
        textSize = USERNAME_TEXT_SIZE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val textWidth = textPaint.measureText(trimmedName)
    val fontMetrics = textPaint.fontMetrics
    val textHeight = fontMetrics.descent - fontMetrics.ascent
    val pillWidth = textWidth + (horizontalPadding * 2)
    val pillHeight = textHeight + (verticalPadding * 2)
    val avatarSide = avatarBitmap.width.coerceAtLeast(1)
    val sideSpace = gap + pillWidth
    val canvasWidth = (sideSpace + avatarSide + sideSpace).toInt()
    val canvasHeight = maxOf(avatarBitmap.height, pillHeight.toInt())
    val avatarLeft = sideSpace

    val output = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawBitmap(avatarBitmap, avatarLeft, (canvasHeight - avatarBitmap.height) / 2f, null)

    val pillTop = (canvasHeight - avatarBitmap.height) / 2f
    val pillLeft =
      if (nameOnRight) {
        avatarLeft + avatarSide + gap
      } else {
        avatarLeft - gap - pillWidth
      }
    val pillRect = RectF(pillLeft, pillTop, pillLeft + pillWidth, pillTop + pillHeight)
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, fillPaint)
    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#D2D2D4")
      }
    val inset = borderPaint.strokeWidth / 2f
    canvas.drawRoundRect(
      RectF(
        pillRect.left + inset,
        pillRect.top + inset,
        pillRect.right - inset,
        pillRect.bottom - inset
      ),
      pillHeight / 2f,
      pillHeight / 2f,
      borderPaint
    )

    val baseline = pillRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
    canvas.drawText(trimmedName, pillRect.left + horizontalPadding, baseline, textPaint)
    return output
  }

  private fun avatarAtMarkerSize(source: Bitmap): Bitmap {
    if (source.width == AVATAR_SIZE && source.height == AVATAR_SIZE) return source
    return Bitmap.createScaledBitmap(source, AVATAR_SIZE, AVATAR_SIZE, true)
  }

  private fun placeholderAvatar(side: Int): Bitmap {
    val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val radius = side / 2f
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6E6E8") }
    canvas.drawCircle(radius, radius, radius - 2f, fillPaint)
    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.WHITE
      }
    canvas.drawCircle(radius, radius, radius - 2f, borderPaint)
    return output
  }

  fun bitmapFromFile(path: String): Bitmap {
    return try {
      BitmapFactory.decodeFile(path)
    } catch (e: Exception) {
      return BitmapFactory.decodeResource(context.resources, R.drawable.ic_user_offline)
    }
  }


  fun downloadImageToTemp(
    context: Context,
    urlString: String,
    userId: String,
    completion: (Result<Pair<Bitmap, Uri>>) -> Unit
  ) {
    val tempDir = context.cacheDir
    val file = File(tempDir, "$userId.jpg")

    // If already exists, return immediately
    if (file.exists()) {
      val bitmap = BitmapFactory.decodeFile(file.absolutePath)
      completion(Result.success(Pair(bitmap, Uri.fromFile(file))))
      return
    }

    thread {
      try {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.doInput = true
        connection.connect()

        val inputStream = connection.inputStream
        val originalBitmap = BitmapFactory.decodeStream(inputStream)

        if (originalBitmap == null) {
          completion(Result.failure(Exception("Invalid image data")))
          return@thread
        }

        // Apply rounded corners + border (like Swift version)
        val rounded =
          originalBitmap.withRounded(borderWidth = 5f, borderColor = Color.WHITE)

        // Save bitmap to temp file
        FileOutputStream(file).use { out ->
          rounded.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        completion(Result.success(Pair(rounded, Uri.fromFile(file))))

      } catch (e: Exception) {
        completion(Result.failure(e))
      }
    }
  }

  fun Bitmap.withRounded(
    borderWidth: Float = 5f,
    borderColor: Int = Color.WHITE,
    targetSize: Int = AVATAR_SIZE
  ): Bitmap {
    val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Step 1: Crop the bitmap to a square (centered)
    val squareSize = minOf(width, height)
    val xOffset = (width - squareSize) / 2
    val yOffset = (height - squareSize) / 2
    val squareBitmap = Bitmap.createBitmap(this, xOffset, yOffset, squareSize, squareSize)

    // Step 2: Scale the square bitmap to target size
    val scaledBitmap = Bitmap.createScaledBitmap(squareBitmap, targetSize, targetSize, true)

    // Step 3: Draw circular image using BitmapShader
    val shader = BitmapShader(scaledBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    paint.shader = shader
    val radius = targetSize / 2f
    canvas.drawCircle(radius, radius, radius - borderWidth, paint)

    // Step 4: Draw border
    if (borderWidth > 0) {
      val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = borderColor
        strokeWidth = borderWidth
      }
      canvas.drawCircle(radius, radius, radius - borderWidth , borderPaint)
    }

    return output
  }
}

private class CarEvaluator : TypeEvaluator<Point> {
  override fun evaluate(fraction: Float, startValue: Point, endValue: Point): Point {
    val lat = startValue.latitude() + (endValue.latitude() - startValue.latitude()) * fraction
    val lon = startValue.longitude() + (endValue.longitude() - startValue.longitude()) * fraction
    return Point.fromLngLat(lon, lat)
  }
}

private class WaypointCalloutView(context: android.content.Context, title: String) : View(context) {
  private val density = resources.displayMetrics.density
  private val tail = 8f * density
  private val horizontalPadding = 12f * density
  private val verticalPadding = 8f * density
  private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.parseColor("#1C1C1D")
    textSize = 40f
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
  }
  private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    style = Paint.Style.FILL
    setShadowLayer(4f * density, 0f, 1.5f * density, Color.argb(48, 0, 0, 0))
  }
  private val textLayout: StaticLayout
  val calloutWidth: Int
  val calloutHeight: Int

  init {
    setLayerType(LAYER_TYPE_SOFTWARE, null)
    isClickable = true
    val maxBubble = (220f * density).toInt()
    val minBubble = (72f * density).toInt()
    val maxTextWidth = (maxBubble - horizontalPadding * 2).toInt().coerceAtLeast(1)
    val measuring = textLayout(title, maxTextWidth)
    var usedWidth = 0f
    for (line in 0 until measuring.lineCount) {
      usedWidth = maxOf(usedWidth, measuring.getLineWidth(line))
    }
    val textWidth = ceil(usedWidth.toDouble()).toInt().coerceIn(1, maxTextWidth)
    textLayout = if (textWidth == maxTextWidth) measuring else textLayout(title, textWidth)
    calloutWidth = (textLayout.width + horizontalPadding * 2).toInt().coerceIn(minBubble, maxBubble)
    calloutHeight = (textLayout.height + verticalPadding * 2 + tail).toInt()
    layoutParams = FrameLayout.LayoutParams(calloutWidth, calloutHeight)
  }

  private fun textLayout(text: String, width: Int): StaticLayout {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      StaticLayout.Builder.obtain(text, 0, text.length, textPaint, width)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setIncludePad(false)
        .setMaxLines(4)
        .build()
    } else {
      @Suppress("DEPRECATION")
      StaticLayout(text, textPaint, width, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false)
    }
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    setMeasuredDimension(layoutParams.width, layoutParams.height)
  }

  override fun onDraw(canvas: Canvas) {
    val bodyBottom = height - tail
    val inset = 2f * density
    canvas.drawRoundRect(
      RectF(inset, inset, width - inset, bodyBottom),
      10f * density,
      10f * density,
      fillPaint
    )
    val mid = width / 2f
    val tailPath = Path().apply {
      moveTo(mid - 7f * density, bodyBottom - 1f)
      lineTo(mid, height - inset)
      lineTo(mid + 7f * density, bodyBottom - 1f)
      close()
    }
    canvas.drawPath(tailPath, fillPaint)
    canvas.save()
    canvas.translate((width - textLayout.width) / 2f, verticalPadding)
    textLayout.draw(canvas)
    canvas.restore()
  }
}
