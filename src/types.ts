import type { StyleProp, ViewStyle } from 'react-native';

import type { Language } from './locals';

export type Coordinate = {
  latitude: number;
  longitude: number;
};

export type Waypoint = Coordinate & {
  name?: string;
  /**
   * When true, reaching this stop starts the next leg. `onArrive` still waits
   * until the whole route is finished.
   * @Default true
   */
  separatesLegs?: boolean;
};

export type WaypointEvent = Coordinate & {
  /**
   * Name of Waypoint if provided or index of legs/waypoint
   * @available iOS
   **/
  name?: string;
  /**
   * Index of legs/waypoint
   * @available Android
   **/
  index?: number;
};

export type Location = {
  latitude: number;
  longitude: number;
  heading: number;
  accuracy: number;
};

export type NativeEvent<T> = {
  nativeEvent: T;
};

export type RouteProgress = {
  distanceTraveled: number;
  durationRemaining: number;
  fractionTraveled: number;
  distanceRemaining: number;
};

export type MapboxEvent = {
  message?: string;
};

export type NativeEventsProps = {
  onLocationChange?: (event: NativeEvent<Location>) => void;
  onRouteProgressChange?: (event: NativeEvent<RouteProgress>) => void;
  onError?: (event: NativeEvent<MapboxEvent>) => void;
  onCancelNavigation?: (event: NativeEvent<MapboxEvent>) => void;
  onArrive?: (event: NativeEvent<WaypointEvent>) => void;
};

export interface MapboxNavigationProps {
  style?: StyleProp<ViewStyle>;
  mute?: boolean;
  showCancelButton?: boolean;
  startOrigin: Coordinate;
  waypoints?: Waypoint[];
  separateLegs?: boolean;
  destination: Coordinate & { title?: string };
  language?: Language;
  distanceUnit?: 'metric' | 'imperial';

  /**
   * Specifies the mode of travel for navigation.
   *
   * - 'driving': Standard driving mode that does not take live traffic conditions into account.
   * - 'driving-traffic': Driving mode that considers current traffic conditions to avoid congestion.
   * - 'walking': Navigation for pedestrians.
   * - 'cycling': Navigation optimized for cyclists.
   *
   * @Default "driving-traffic"
   */
  travelMode?: 'driving' | 'driving-traffic' | 'walking' | 'cycling';

  /**
   * [iOS only]
   * @Default false
   */
  showsEndOfRouteFeedback?: boolean;

  /**
   * Hide status of bar on navigation [iOS only]
   * @Default false
   */
  hideStatusView?: boolean;

  /**
   * Location simulation for debug.
   * @Default false
   * @available iOS
   * @android Planned for next release
   */
  shouldSimulateRoute?: boolean;

  /**
   * When true, navigation uses `directionsResponse` from React Native and does not
   * request a route from the Mapbox Directions API. Rerouting is also disabled.
   * When false or omitted, the SDK requests the route from origin, destination, and waypoints.
   * @Default false
   */
  customizedRoute?: boolean;

  /**
   * Draws a username beside each participant photo. The name stays on the right
   * unless that would overlap another name, in which case it moves to the left.
   * Photos stay centered either way. When false, only the photo is shown.
   * @Default false
   */
  showUserName?: boolean;

  /**
   * Complete Mapbox Directions API response to navigate.
   * Pass the JSON string or the response object. Used only when `customizedRoute` is true.
   * The response must include the route geometry, legs, steps, maneuvers, distance,
   * duration, banner instructions, voice instructions, and intersections.
   */
  directionsResponse?: string | Record<string, unknown>;

  onLocationChange?: (location: Location) => void;
  onRouteProgressChange?: (progress: RouteProgress) => void;
  onError?: (error: MapboxEvent) => void;
  onCancelNavigation?: (event: MapboxEvent) => void;
  onArrive?: (point: WaypointEvent) => void;
}
