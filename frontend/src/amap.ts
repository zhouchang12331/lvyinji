export type Coordinates = { lng: number; lat: number }
export type Place = {
  id?: string
  name: string
  address?: string
  pname?: string
  cityname?: string
  adname?: string
  location?: Coordinates
}

export interface MapView {
  add(marker: Marker): void
  on(event: 'click', callback: (event: { lnglat: Coordinates }) => void): void
  setZoomAndCenter(zoom: number, position: Coordinates): void
  destroy(): void
}

interface Marker {
  setPosition(position: Coordinates): void
}

interface AMapSdk {
  Map: new (element: HTMLElement, options: { center: [number, number]; zoom: number; resizeEnable: boolean }) => MapView
  Marker: new (options: { position: Coordinates }) => Marker
  PlaceSearch: new (options: { pageSize: number }) => {
    search(keyword: string, callback: (status: string, result: { poiList?: { pois: Place[] } } | string) => void): void
  }
  Geocoder: new () => {
    getAddress(position: [number, number], callback: (status: string, result: { regeocode?: { formattedAddress: string } } | string) => void): void
  }
  Geolocation: new (options: { noIpLocate: number; timeout: number; enableHighAccuracy: boolean }) => {
    getCurrentPosition(callback: (status: string, result: { position?: Coordinates } | string) => void): void
  }
}

declare global {
  interface Window {
    AMap?: AMapSdk
    _AMapSecurityConfig?: { serviceHost: string }
    lvyinjiLoadAMap?: () => void
  }
}

export const amapConfigured = Boolean(import.meta.env.VITE_AMAP_KEY?.trim())
let sdkRequest: Promise<AMapSdk> | undefined

export function loadAMap(): Promise<AMapSdk> {
  if (sdkRequest) return sdkRequest
  const key = import.meta.env.VITE_AMAP_KEY?.trim()
  if (!key) return Promise.reject(new Error('地图服务暂未配置，可以手动填写地址'))
  sdkRequest = new Promise<AMapSdk>((resolve, reject) => {
    // 安全密钥由同源代理追加，浏览器只持有 Web 端 Key。
    window._AMapSecurityConfig = { serviceHost: window.location.origin + '/_AMapService' }
    const script = document.createElement('script')
    const url = new URL('https://webapi.amap.com/maps')
    url.search = new URLSearchParams({
      v: '2.0', key, callback: 'lvyinjiLoadAMap', plugin: 'AMap.PlaceSearch,AMap.Geocoder,AMap.Geolocation',
    }).toString()
    const fail = () => {
      window.clearTimeout(timer)
      delete window.lvyinjiLoadAMap
      script.remove()
      reject(new Error('高德地图加载失败，可以重试或手动填写地址'))
    }
    const timer = window.setTimeout(fail, 10000)
    window.lvyinjiLoadAMap = () => {
      if (!window.AMap?.Map || !window.AMap.PlaceSearch || !window.AMap.Geocoder) {
        fail()
        return
      }
      window.clearTimeout(timer)
      delete window.lvyinjiLoadAMap
      resolve(window.AMap)
    }
    script.src = url.toString()
    script.async = true
    script.onerror = fail
    document.head.append(script)
  }).catch(error => {
    sdkRequest = undefined
    throw error
  })
  return sdkRequest
}
