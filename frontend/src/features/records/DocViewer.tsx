import { DocumentSheet } from '../../components/shared/DocumentSheet'
import { useDocViewer } from './DocViewerContext'

/** Document viewer for the patient app: the shared DocumentSheet driven by `?doc=`. */
export function DocViewer() {
  const { docId, close } = useDocViewer()
  return <DocumentSheet docId={docId} onClose={close} />
}
