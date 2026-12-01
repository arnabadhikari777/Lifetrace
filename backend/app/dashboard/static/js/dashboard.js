function initMap() {
  const el = document.getElementById('map');
  if (!el || typeof google === 'undefined') return;
  const devices = window.LIFETRACE_DEVICES || [];
  const withLoc = devices.filter(d => d.live_location && d.live_location.latitude != null);
  if (!withLoc.length) {
    el.innerHTML = '<p style="padding:1rem;color:#8b9bb4">No location to display.</p>';
    return;
  }
  const first = withLoc[0].live_location;
  const map = new google.maps.Map(el, {
    zoom: 12,
    center: { lat: first.latitude, lng: first.longitude },
    mapTypeId: 'roadmap',
  });
  withLoc.forEach(d => {
    const loc = d.live_location;
    new google.maps.Marker({
      position: { lat: loc.latitude, lng: loc.longitude },
      map,
      title: d.device_name || d.device_id,
    });
  });
}
