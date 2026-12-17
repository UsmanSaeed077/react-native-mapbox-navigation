import { Button, NativeModules, StyleSheet, Text, View } from 'react-native';

import MapboxNavigation from '@pawan-pk/react-native-mapbox-navigation';
import { useEffect, useRef, useState } from 'react';
import type { MapboxNavigationRef } from '@pawan-pk/react-native-mapbox-navigation';
import useRandomUsers from './realTimeList';

const { ParticipantsManager } = NativeModules;
const directionsResponse = require('./customDirectionsResponse.json');

type SavedWaypoint = {
  location: [number, number];
  name: string;
};

const routePoints = (
  (directionsResponse?.waypoints ?? []) as SavedWaypoint[]
).map((waypoint) => ({
  latitude: waypoint?.location?.[1] || 0,
  longitude: waypoint?.location?.[0] || 0,
  name: waypoint?.name || '',
}));

const firstPoint = routePoints[0];
const lastPoint = routePoints[routePoints.length - 1];

const startOrigin = {
  latitude: firstPoint?.latitude ?? 0,
  longitude: firstPoint?.longitude ?? 0,
};

const destination = {
  latitude: lastPoint?.latitude || 0,
  longitude: lastPoint?.longitude || 0,
  title: lastPoint?.name || 'Destination',
};

const waypoints = routePoints?.slice(1, -1).map((point) => ({
  latitude: point?.latitude || 0,
  longitude: point?.longitude || 0,
  name: point.name,
  separatesLegs: true,
}));

export default function App() {
  const [navigating, setNavigating] = useState(false);
  const navigationRef = useRef<MapboxNavigationRef>(null);
  const participants = useRandomUsers(); // This changes over time

  // 🆕 keep track of last synced participants
  const lastParticipantsRef = useRef<string | null>(null);

  useEffect(() => {
    if (!ParticipantsManager) {
      console.error('❌ ParticipantsManager not found');
      return;
    }

    const serialized = JSON.stringify(participants);

    if (serialized !== lastParticipantsRef.current) {
      lastParticipantsRef.current = serialized;
      ParticipantsManager.updateParticipants(participants);
      console.log('✅ Updated participants:', participants.length);
    } else {
      console.log('⚡ Skipped duplicate participants update');
    }
  }, [participants]);

  if (!navigating) {
    return (
      <View style={styles.container}>
        <View style={styles.main}>
          <Text style={styles.heading}>
            Hit below button to start navigating
          </Text>
          <Button
            onPress={() => setNavigating(true)}
            title="Start Navigation"
          />
        </View>
      </View>
    );
  }

  return (
    <MapboxNavigation
      ref={navigationRef}
      customizedRoute
      showContinuousAlternatives={false}
      showReportButton={false}
      showsReportFeedback={false}
      showBottomBanner={true}
      showMapboxLogo={false}
      showAttributionButton={false}
      directionsResponse={directionsResponse}
      startOrigin={startOrigin}
      destination={destination}
      waypoints={waypoints}
      style={styles.map}
      shouldSimulateRoute={true}
      showCancelButton={false}
      language="en"
      distanceUnit="imperial"
      travelMode="driving"
      mute={true}
      showsEndOfRouteFeedback={false}
      hideStatusView={false}
      showUserName
      onCancelNavigation={() => {
        navigationRef.current?.stopNavigation();
        setNavigating(false);
      }}
      onArrive={(point) => {
        console.log('onArrive', point);
      }}
      onError={(error) => {
        console.log('onError', error);
      }}
      onLocationChange={(location) => {
        console.log('onLocationChange', location);
      }}
    />
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  main: {
    marginTop: 100,
  },
  heading: {
    fontSize: 24,
    fontWeight: 'bold',
    marginBottom: 20,
    textAlign: 'center',
  },
  map: {
    backgroundColor: 'white',
    flex: 1,
  },
});
