import { makeLesson } from '../lib/ai.js'
import { endpoint } from '../lib/endpoint.js'

export default endpoint('lesson', makeLesson, 12)
